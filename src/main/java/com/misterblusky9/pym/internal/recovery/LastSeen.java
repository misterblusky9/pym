package com.misterblusky9.pym.internal.recovery;

import com.misterblusky9.pym.api.Hosted;
import com.misterblusky9.pym.internal.PymMod;
import com.misterblusky9.pym.internal.mixin.sable.ChunkMapAccessor;
import com.mojang.authlib.GameProfile;
import com.mojang.logging.LogUtils;
import dev.ryanhcode.sable.Sable;
import dev.ryanhcode.sable.api.sublevel.ServerSubLevelContainer;
import dev.ryanhcode.sable.api.sublevel.SubLevelContainer;
import dev.ryanhcode.sable.sublevel.ServerSubLevel;
import dev.ryanhcode.sable.sublevel.SubLevel;
import dev.ryanhcode.sable.sublevel.plot.PlotChunkHolder;
import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.component.TypedDataComponent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtOps;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ChunkHolder;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HasCustomInventoryScreen;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.npc.InventoryCarrier;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.BundleContents;
import net.minecraft.world.item.component.ItemContainerContents;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.ChunkDataEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import java.util.stream.Stream;

@EventBusSubscriber(modid = PymMod.MOD_ID)
public final class LastSeen extends SavedData {
    public enum Kind { HELD, BLOCK, ENTITY, MOB, GROUND, DESPAWNED, DELETED }

    public record Place(Kind kind, String name, @Nullable GlobalPos at, String holder, long time, boolean gone) {
        public boolean safe() {
            return !gone && (kind == Kind.HELD || kind == Kind.BLOCK || kind == Kind.ENTITY);
        }

        private boolean same(@Nullable Place other) {
            return other != null && kind == other.kind && gone == other.gone && name.equals(other.name)
                    && holder.equals(other.holder) && Objects.equals(at, other.at);
        }

        private Place left(long now) {
            return switch (kind) {
                case HELD -> new Place(Kind.DELETED, name, null, "", now, false);
                case BLOCK, ENTITY -> new Place(kind, name, at, holder, now, true);
                case MOB, GROUND -> new Place(Kind.DELETED, "", at, "", now, false);
                case DESPAWNED, DELETED -> this;
            };
        }

        public List<Component> lines() {
            Component where = at == null ? null : position(at);
            return switch (kind) {
                case HELD -> List.of(line("held", name));
                case BLOCK -> List.of(inside(BuiltInRegistries.BLOCK.get(ResourceLocation.parse(name)).getName(), where));
                case ENTITY -> List.of(inside(entityName(), where));
                case MOB -> List.of(line("held_at", entityName(), where));
                case GROUND -> List.of(line("ground", where));
                case DESPAWNED -> List.of(line("despawned", where));
                case DELETED -> where != null ? List.of(line("deleted_at", where)) : name.isEmpty()
                        ? List.of(line("deleted")) : List.of(line("deleted"), line("last_held", name));
            };
        }

        private Component inside(Component name, @Nullable Component where) {
            String key = gone ? "last_inside" : "inside";
            return where == null ? line(key, name) : line(key + "_at", name, where);
        }

        private Component entityName() {
            return BuiltInRegistries.ENTITY_TYPE.get(ResourceLocation.parse(name)).getDescription();
        }
    }

    private static final String FILE_ID = "pym_last_seen";
    private static final String CUSTOM_DATA = "minecraft:custom_data";
    private static final String PACKAGE = "create:package";
    private static final int LOOK_INTERVAL = 20;

    private final Map<UUID, Place> places = new HashMap<>();
    private final Map<String, Set<UUID>> byHolder = new HashMap<>();
    private boolean readOffline;

    static LastSeen get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(
                new Factory<>(LastSeen::new, LastSeen::load), FILE_ID);
    }

    static Component line(String key, Object... args) {
        return Component.translatable("pym.recover." + key, args);
    }

    static Component position(GlobalPos at) {
        BlockPos pos = at.pos();
        ResourceLocation dimension = at.dimension().location();
        return line("position", pos.getX(), pos.getY(), pos.getZ(),
                dimension.getNamespace().equals(ResourceLocation.DEFAULT_NAMESPACE) ? dimension.getPath() : dimension.toString());
    }

    @Nullable Place of(Collection<UUID> tokens) {
        Place newest = null;
        for (UUID token : tokens) {
            Place place = places.get(token);
            if (place != null && (newest == null || place.time() > newest.time())) newest = place;
        }
        return newest;
    }

    void deleted(Collection<UUID> tokens, String by) {
        long now = System.currentTimeMillis();
        for (UUID token : tokens) put(token, new Place(Kind.DELETED, by, null, "", now, false));
    }

    private void put(UUID token, Place place) {
        Place before = places.get(token);
        if (place.same(before)) return;
        if (before != null) {
            Set<UUID> sharing = byHolder.get(before.holder());
            if (sharing != null && sharing.remove(token) && sharing.isEmpty()) byHolder.remove(before.holder());
        }
        places.put(token, place);
        if (!place.holder().isEmpty() && !place.gone())
            byHolder.computeIfAbsent(place.holder(), ignored -> new HashSet<>()).add(token);
        setDirty();
    }

    private void settle(String holder, Map<UUID, Place> there) {
        Set<UUID> before = byHolder.get(holder);
        if (before == null && there.isEmpty()) return;
        long now = System.currentTimeMillis();
        if (before != null) for (UUID token : List.copyOf(before))
            if (!there.containsKey(token)) put(token, places.get(token).left(now));
        there.forEach(this::put);
    }

    void refresh(MinecraftServer server) {
        for (ServerLevel level : server.getAllLevels()) {
            ServerSubLevelContainer container = SubLevelContainer.getContainer(level);
            for (ChunkHolder holder : List.copyOf(((ChunkMapAccessor) level.getChunkSource().chunkMap).pym$getChunks().values())) {
                ChunkAccess chunk = holder.getChunkIfPresent(ChunkStatus.FULL);
                if (!(chunk instanceof LevelChunk loaded) || !loaded.isUnsaved()
                        || container != null && container.inBounds(loaded.getPos())) continue;
                settle(chunkHolder(level, loaded.getPos().toLong()),
                        blocks(level, loaded, null, blockEntities(loaded), chunkHolder(level, loaded.getPos().toLong())));
            }
            if (container != null) for (ServerSubLevel subLevel : List.copyOf(container.getAllSubLevels())) {
                if (subLevel.isRemoved()) continue;
                ListTag saved = new ListTag();
                for (PlotChunkHolder holder : subLevel.getPlot().getLoadedChunks()) saved.addAll(blockEntities(holder.getChunk()));
                settle(subLevelHolder(subLevel), blocks(level, level, subLevel, saved, subLevelHolder(subLevel)));
            }
            for (Entity entity : level.getAllEntities()) look(level, entity);
        }
        if (!readOffline) readOffline(server);
        for (ServerPlayer player : server.getPlayerList().getPlayers()) look(player);
    }

    private static ListTag blockEntities(LevelChunk chunk) {
        ListTag saved = new ListTag();
        for (BlockEntity blockEntity : List.copyOf(chunk.getBlockEntities().values())) {
            if (blockEntity.isRemoved()) continue;
            try {
                saved.add(blockEntity.saveWithFullMetadata(chunk.getLevel().registryAccess()));
            } catch (RuntimeException exception) {
                LogUtils.getLogger().error("Could not look inside {}", blockEntity.getType(), exception);
            }
        }
        return saved;
    }

    private static Map<UUID, Place> blocks(ServerLevel level, BlockGetter blocks, @Nullable ServerSubLevel subLevel,
                                           ListTag saved, String holder) {
        Map<UUID, Place> there = new HashMap<>();
        long now = System.currentTimeMillis();
        for (Tag tag : saved) {
            CompoundTag blockEntity = (CompoundTag) tag;
            Set<UUID> tokens = tokens(level.registryAccess(), blockEntity);
            if (tokens.isEmpty()) continue;
            BlockPos pos = new BlockPos(blockEntity.getInt("x"), blockEntity.getInt("y"), blockEntity.getInt("z"));
            String block = BuiltInRegistries.BLOCK.getKey(blocks.getBlockState(pos).getBlock()).toString();
            GlobalPos at = subLevel == null ? GlobalPos.of(level.dimension(), pos)
                    : Hosted.isHosted(subLevel) ? null : GlobalPos.of(level.dimension(), BlockPos.containing(
                            subLevel.logicalPose().transformPosition(Vec3.atCenterOf(pos))));
            for (UUID token : tokens) there.put(token, new Place(Kind.BLOCK, block, at, holder, now, false));
        }
        return there;
    }

    private void look(ServerLevel level, Entity entity) {
        if (entity instanceof Player || entity.isRemoved()) return;
        Set<UUID> tokens = new HashSet<>();
        if (entity instanceof ItemEntity item) nested(item.getItem(), tokens);
        else if (entity instanceof LivingEntity living && !(entity instanceof InventoryCarrier)
                && !(entity instanceof HasCustomInventoryScreen) && !typeOf(entity).equals(PACKAGE)) {
            for (EquipmentSlot slot : EquipmentSlot.values()) nested(living.getItemBySlot(slot), tokens);
        } else {
            CompoundTag saved = new CompoundTag();
            try {
                if (entity.saveAsPassenger(saved)) tokens.addAll(tokens(level.registryAccess(), saved));
            } catch (RuntimeException exception) {
                LogUtils.getLogger().error("Could not look inside {}", entity.getType(), exception);
            }
        }
        seen(level, entity.getUUID(), typeOf(entity), entity.position(), tokens);
    }

    private void seen(ServerLevel level, UUID id, String type, Vec3 pos, Set<UUID> tokens) {
        String holder = "e:" + id;
        if (tokens.isEmpty() && !byHolder.containsKey(holder)) return;
        SubLevel under = Sable.HELPER.getContaining(level, pos);
        GlobalPos at = GlobalPos.of(level.dimension(), BlockPos.containing(
                under == null ? pos : under.logicalPose().transformPosition(pos)));
        EntityType<?> entity = EntityType.byString(type).orElse(EntityType.ITEM);
        Kind kind = entity == EntityType.ITEM || type.equals(PACKAGE) ? Kind.GROUND
                : entity.getCategory() == MobCategory.MISC ? Kind.ENTITY : Kind.MOB;
        Place place = new Place(kind, type, at, holder, System.currentTimeMillis(), false);
        Map<UUID, Place> there = new HashMap<>();
        for (UUID token : tokens) there.put(token, place);
        settle(holder, there);
    }

    private void look(ServerPlayer player) {
        Set<UUID> tokens = new HashSet<>();
        Recovery.carried(player, stack -> nested(stack, tokens));
        for (int i = 0; i < player.inventoryMenu.slots.size(); i++) nested(player.inventoryMenu.getSlot(i).getItem(), tokens);
        held(player.getUUID(), player.getGameProfile().getName(), tokens);
    }

    private void held(UUID player, String name, Set<UUID> tokens) {
        String holder = "p:" + player;
        Map<UUID, Place> there = new HashMap<>();
        for (UUID token : tokens)
            there.put(token, new Place(Kind.HELD, name, null, holder, System.currentTimeMillis(), false));
        settle(holder, there);
    }

    private void readOffline(MinecraftServer server) {
        readOffline = true;
        setDirty();
        Path folder = server.getWorldPath(LevelResource.PLAYER_DATA_DIR);
        if (!Files.isDirectory(folder)) return;
        try (Stream<Path> files = Files.list(folder)) {
            for (Path file : files.filter(path -> path.toString().endsWith(".dat")).toList()) {
                String name = file.getFileName().toString();
                UUID id;
                try {
                    id = UUID.fromString(name.substring(0, name.length() - 4));
                } catch (IllegalArgumentException ignored) {
                    continue;
                }
                if (server.getPlayerList().getPlayer(id) != null) continue;
                Set<UUID> tokens;
                try {
                    tokens = tokens(server.registryAccess(), NbtIo.readCompressed(file, NbtAccounter.unlimitedHeap()));
                } catch (IOException | RuntimeException exception) {
                    LogUtils.getLogger().error("Could not read player data {}", name, exception);
                    continue;
                }
                tokens.removeIf(places::containsKey);
                if (tokens.isEmpty()) continue;
                held(id, server.getProfileCache() == null ? id.toString() : server.getProfileCache().get(id)
                        .map(GameProfile::getName).orElse(id.toString()), tokens);
            }
        } catch (IOException exception) {
            LogUtils.getLogger().error("Could not list player data", exception);
        }
    }

    private static Set<UUID> tokens(RegistryAccess registries, Tag tag) {
        Set<UUID> found = new HashSet<>();
        walk(registries, tag, found::add);
        return found;
    }

    private static void walk(HolderLookup.Provider registries, @Nullable Tag tag, Consumer<UUID> out) {
        if (tag instanceof CompoundTag compound) {
            if (compound.contains("id", Tag.TAG_STRING)
                    && compound.get("components") instanceof CompoundTag components && components.contains(CUSTOM_DATA))
                ItemStack.CODEC.parse(registries.createSerializationContext(NbtOps.INSTANCE), compound).result()
                        .ifPresent(stack -> Recovery.tokens(stack, out));
            for (String key : compound.getAllKeys()) walk(registries, compound.get(key), out);
        } else if (tag instanceof ListTag list
                && (list.getElementType() == Tag.TAG_COMPOUND || list.getElementType() == Tag.TAG_LIST)) {
            for (Tag entry : list) walk(registries, entry, out);
        }
    }

    private static void nested(ItemStack stack, Set<UUID> out) {
        if (stack.isEmpty()) return;
        Recovery.tokens(stack, out::add);
        for (TypedDataComponent<?> component : stack.getComponents()) {
            if (component.value() instanceof ItemContainerContents contents)
                contents.nonEmptyItems().forEach(item -> nested(item, out));
            else if (component.value() instanceof BundleContents contents)
                contents.items().forEach(item -> nested(item, out));
        }
    }

    private static String typeOf(Entity entity) {
        return EntityType.getKey(entity.getType()).toString();
    }

    private static String chunkHolder(ServerLevel level, long chunk) {
        return "c:" + level.dimension().location() + ":" + chunk;
    }

    private static String subLevelHolder(ServerSubLevel subLevel) {
        return "s:" + subLevel.getUniqueId();
    }

    private static void onServer(MinecraftServer server, Consumer<LastSeen> change) {
        if (server.isSameThread()) change.accept(get(server));
        else server.execute(() -> change.accept(get(server)));
    }

    public static void saved(ServerSubLevel subLevel, CompoundTag plot) {
        if (Recovery.idle()) return;
        ListTag saved = new ListTag();
        CompoundTag chunks = plot.getCompound("chunks");
        for (String key : chunks.getAllKeys())
            saved.addAll(chunks.getCompound(key).getList("block_entities", Tag.TAG_COMPOUND));
        ServerLevel level = subLevel.getLevel();
        onServer(level.getServer(), seen -> seen.settle(subLevelHolder(subLevel),
                blocks(level, level, subLevel, saved, subLevelHolder(subLevel))));
    }

    public static void saved(ServerLevel level, ListTag entities) {
        if (Recovery.idle()) return;
        onServer(level.getServer(), seen -> {
            for (Tag tag : entities) {
                CompoundTag entity = (CompoundTag) tag;
                ListTag pos = entity.getList("Pos", Tag.TAG_DOUBLE);
                if (entity.hasUUID("UUID")) seen.seen(level, entity.getUUID("UUID"), entity.getString("id"),
                        new Vec3(pos.getDouble(0), pos.getDouble(1), pos.getDouble(2)),
                        tokens(level.registryAccess(), entity));
            }
        });
    }

    @SubscribeEvent
    public static void onChunkSave(ChunkDataEvent.Save event) {
        if (Recovery.idle() || !(event.getLevel() instanceof ServerLevel level)
                || !(event.getChunk() instanceof LevelChunk chunk)) return;
        String holder = chunkHolder(level, chunk.getPos().toLong());
        ListTag saved = event.getData().getList("block_entities", Tag.TAG_COMPOUND);
        Map<UUID, Place> there = saved.isEmpty() ? Map.of() : blocks(level, chunk, null, saved, holder);
        onServer(level.getServer(), seen -> seen.settle(holder, there));
    }

    @SubscribeEvent
    public static void onJoin(EntityJoinLevelEvent event) {
        if (Recovery.idle() || !(event.getLevel() instanceof ServerLevel level)) return;
        Entity entity = event.getEntity();
        if (entity instanceof ItemEntity || typeOf(entity).equals(PACKAGE))
            onServer(level.getServer(), seen -> seen.look(level, entity));
    }

    @SubscribeEvent
    public static void onLeave(EntityLeaveLevelEvent event) {
        if (Recovery.idle() || !(event.getLevel() instanceof ServerLevel level)) return;
        Entity entity = event.getEntity();
        Entity.RemovalReason reason = entity.getRemovalReason();
        if (reason == null || !reason.shouldDestroy() || entity instanceof Player) return;
        LastSeen seen = get(level.getServer());
        String holder = "e:" + entity.getUUID();
        Set<UUID> tokens = seen.byHolder.get(holder);
        if (tokens == null) return;
        if (!(entity instanceof ItemEntity item) || item.getAge() < item.lifespan) {
            seen.settle(holder, Map.of());
            return;
        }
        long now = System.currentTimeMillis();
        for (UUID token : List.copyOf(tokens))
            seen.put(token, new Place(Kind.DESPAWNED, "", seen.places.get(token).at(), "", now, false));
    }

    @SubscribeEvent
    public static void onPlayerTick(PlayerTickEvent.Post event) {
        if (!Recovery.idle() && event.getEntity() instanceof ServerPlayer player
                && (player.tickCount + player.getId()) % LOOK_INTERVAL == 0
                && player.server.getPlayerList().getPlayer(player.getUUID()) == player) get(player.server).look(player);
    }

    @SubscribeEvent
    public static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (!Recovery.idle() && event.getEntity() instanceof ServerPlayer player) get(player.server).look(player);
    }

    @SubscribeEvent
    public static void onStopping(ServerStoppingEvent event) {
        if (!Recovery.idle()) get(event.getServer()).refresh(event.getServer());
    }

    private static LastSeen load(CompoundTag tag, HolderLookup.Provider registries) {
        LastSeen data = new LastSeen();
        data.readOffline = tag.getBoolean("read_offline");
        for (Tag entry : tag.getList("places", Tag.TAG_COMPOUND)) {
            CompoundTag saved = (CompoundTag) entry;
            int kind = saved.getInt("kind");
            if (!saved.hasUUID("token") || kind < 0 || kind >= Kind.values().length) continue;
            GlobalPos at = saved.contains("dimension") ? GlobalPos.of(ResourceKey.create(Registries.DIMENSION,
                    ResourceLocation.parse(saved.getString("dimension"))), BlockPos.of(saved.getLong("pos"))) : null;
            data.put(saved.getUUID("token"), new Place(Kind.values()[kind], saved.getString("name"), at,
                    saved.getString("holder"), saved.getLong("time"), saved.getBoolean("gone")));
        }
        data.setDirty(false);
        return data;
    }

    @Override
    public CompoundTag save(CompoundTag tag, HolderLookup.Provider registries) {
        ListTag saved = new ListTag();
        places.forEach((token, place) -> {
            CompoundTag entry = new CompoundTag();
            entry.putUUID("token", token);
            entry.putInt("kind", place.kind().ordinal());
            entry.putString("name", place.name());
            if (place.at() != null) {
                entry.putString("dimension", place.at().dimension().location().toString());
                entry.putLong("pos", place.at().pos().asLong());
            }
            entry.putString("holder", place.holder());
            entry.putLong("time", place.time());
            entry.putBoolean("gone", place.gone());
            saved.add(entry);
        });
        tag.put("places", saved);
        tag.putBoolean("read_offline", readOffline);
        return tag;
    }

    private LastSeen() {}
}
