package com.misterblusky9.pym.internal.network;

import com.misterblusky9.pym.internal.PymMod;
import com.misterblusky9.pym.internal.recovery.LostAndFoundMenu;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;

public record LostAndFoundSearchPayload(String text) implements CustomPacketPayload {
    public static final Type<LostAndFoundSearchPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(PymMod.MOD_ID, "lost_and_found_search"));

    public static final StreamCodec<ByteBuf, LostAndFoundSearchPayload> STREAM_CODEC =
            ByteBufCodecs.stringUtf8(50).map(LostAndFoundSearchPayload::new, LostAndFoundSearchPayload::text);

    public void handle(ServerPlayer player) {
        if (player.containerMenu instanceof LostAndFoundMenu menu) menu.search(text);
    }

    @Override
    public Type<LostAndFoundSearchPayload> type() {
        return TYPE;
    }
}
