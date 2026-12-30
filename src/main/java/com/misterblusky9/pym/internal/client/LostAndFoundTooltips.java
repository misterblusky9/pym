package com.misterblusky9.pym.internal.client;

import com.misterblusky9.pym.internal.recovery.Recovery;
import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.item.component.CustomData;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.FormatStyle;
import java.util.List;

public final class LostAndFoundTooltips {
    private static final DateTimeFormatter LAST_SEEN = DateTimeFormatter
            .ofLocalizedDateTime(FormatStyle.MEDIUM, FormatStyle.SHORT).withZone(ZoneId.systemDefault());

    public static void onTooltip(ItemTooltipEvent event) {
        List<Component> tooltip = event.getToolTip();
        CustomData data = event.getItemStack().get(DataComponents.CUSTOM_DATA);
        if (tooltip.isEmpty() || data == null) return;
        int at = Math.min(1, tooltip.size());
        if (data.contains(Recovery.MISSING)) tooltip.add(at, Component.translatable("pym.recover.missing")
                .withStyle(style -> style.withItalic(false).withColor(ChatFormatting.GRAY)));
        else if (data.contains(Recovery.LAST_SEEN)) tooltip.add(at, Component.literal(LAST_SEEN.format(
                Instant.ofEpochMilli(data.copyTag().getLong(Recovery.LAST_SEEN)))).withStyle(ChatFormatting.GREEN));
        for (Tag line : data.getUnsafe().getList(Recovery.PLACE, Tag.TAG_STRING)) {
            MutableComponent place = event.getContext().registries() == null ? null
                    : Component.Serializer.fromJson(line.getAsString(), event.getContext().registries());
            if (place != null) tooltip.add(Math.min(++at, tooltip.size()), place.withStyle(ChatFormatting.GRAY));
        }
    }

    private LostAndFoundTooltips() {}
}
