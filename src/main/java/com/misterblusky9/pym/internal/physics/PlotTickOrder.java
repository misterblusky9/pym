package com.misterblusky9.pym.internal.physics;

import com.misterblusky9.pym.internal.mixin.sable.LevelTickersAccessor;
import dev.ryanhcode.sable.sublevel.plot.ServerLevelPlot;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongArrayList;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.world.level.block.entity.TickingBlockEntity;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

public final class PlotTickOrder {
    public static final String ORDER = "pym_tick_order";

    public static void store(ServerLevelPlot plot, CompoundTag tag) {
        LongArrayList order = new LongArrayList();
        LevelTickersAccessor level = (LevelTickersAccessor) plot.getSubLevel().getLevel();
        collect(plot, level.pym$getTickers(), order);
        collect(plot, level.pym$getPendingTickers(), order);
        if (order.size() > 1) tag.putLongArray(ORDER, order.toLongArray());
    }

    public static void restore(ServerLevelPlot plot, CompoundTag tag) {
        if (!tag.contains(ORDER, Tag.TAG_LONG_ARRAY)) return;
        long[] order = tag.getLongArray(ORDER);
        Long2IntOpenHashMap ranks = new Long2IntOpenHashMap(order.length);
        ranks.defaultReturnValue(Integer.MAX_VALUE);
        for (int i = 0; i < order.length; i++) ranks.putIfAbsent(order[i], i);
        LevelTickersAccessor level = (LevelTickersAccessor) plot.getSubLevel().getLevel();
        arrange(plot, level.pym$getTickers(), ranks);
        arrange(plot, level.pym$getPendingTickers(), ranks);
    }

    private static void collect(ServerLevelPlot plot, List<TickingBlockEntity> tickers, LongArrayList order) {
        BlockPos centre = plot.getCenterBlock();
        for (TickingBlockEntity ticker : tickers) {
            BlockPos pos = inside(plot, ticker);
            if (pos != null) order.add(pos.subtract(centre).asLong());
        }
    }

    private static void arrange(ServerLevelPlot plot, List<TickingBlockEntity> tickers, Long2IntOpenHashMap ranks) {
        BlockPos centre = plot.getCenterBlock();
        List<Ranked> found = new ArrayList<>();
        List<Integer> slots = new ArrayList<>();
        for (int i = 0; i < tickers.size(); i++) {
            TickingBlockEntity ticker = tickers.get(i);
            BlockPos pos = inside(plot, ticker);
            if (pos == null) continue;
            slots.add(i);
            found.add(new Ranked(ticker, ranks.get(pos.subtract(centre).asLong())));
        }
        found.sort(Comparator.comparingInt(Ranked::rank));
        for (int i = 0; i < found.size(); i++) tickers.set(slots.get(i), found.get(i).ticker());
    }

    private static BlockPos inside(ServerLevelPlot plot, TickingBlockEntity ticker) {
        if (ticker.isRemoved()) return null;
        BlockPos pos = ticker.getPos();
        return pos != null && plot.contains(pos.getX(), pos.getZ()) ? pos : null;
    }

    private record Ranked(TickingBlockEntity ticker, int rank) {}

    private PlotTickOrder() {}
}
