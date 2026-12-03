package com.wok.infantry.stamina;

import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.saveddata.SavedData;

import java.util.Collections;
import java.util.Map;
import java.util.TreeMap;

/** Dimension-local, inclusive boxes. Storage cost depends on box count, never on volume. */
final class WoodlandAreas extends SavedData {
    private final Map<String, BoundingBox> boxes = new TreeMap<>();

    private long revision;

    long revision() { return revision; }

    static WoodlandAreas get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(WoodlandAreas::load, WoodlandAreas::new,
                "wok_infantry_woodland");
    }

    Map<String, BoundingBox> entries() { return Collections.unmodifiableMap(boxes); }

    String containing(BlockPos pos) {
        for (var entry : boxes.entrySet()) {
            if (entry.getValue().isInside(pos)) return entry.getKey();
        }
        return null;
    }

    boolean add(String name, BlockPos a, BlockPos b) {
        if (boxes.putIfAbsent(name, BoundingBox.fromCorners(a, b)) != null) return false;
        revision++;
        setDirty();
        return true;
    }

    boolean remove(String name) {
        if (boxes.remove(name) == null) return false;
        revision++;
        setDirty();
        return true;
    }

    static WoodlandAreas load(CompoundTag root) {
        var result = new WoodlandAreas();
        CompoundTag boxes = root.getCompound("Areas");
        for (String name : boxes.getAllKeys()) {
            CompoundTag box = boxes.getCompound(name);
            if (box.contains("Min", Tag.TAG_LONG) && box.contains("Max", Tag.TAG_LONG)) {
                result.boxes.put(name, BoundingBox.fromCorners(
                        BlockPos.of(box.getLong("Min")), BlockPos.of(box.getLong("Max"))));
            }
        }
        return result;
    }

    @Override public CompoundTag save(CompoundTag root) {
        CompoundTag areas = new CompoundTag();
        boxes.forEach((name, box) -> {
            CompoundTag tag = new CompoundTag();
            tag.putLong("Min", new BlockPos(box.minX(), box.minY(), box.minZ()).asLong());
            tag.putLong("Max", new BlockPos(box.maxX(), box.maxY(), box.maxZ()).asLong());
            areas.put(name, tag);
        });
        root.put("Areas", areas);
        return root;
    }
}
