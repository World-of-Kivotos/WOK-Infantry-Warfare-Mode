package com.wok.infantry.ammo;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.saveddata.SavedData;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

/** Amount spent this battle survives restarts and budget edits. A new battle rotates the session. */
public final class FormationSupplyLedger extends SavedData {
    private UUID session;
    private final Map<String, Integer> spent = new HashMap<>();

    public static FormationSupplyLedger get(MinecraftServer server) {
        return server.overworld().getDataStorage().computeIfAbsent(FormationSupplyLedger::load,
                FormationSupplyLedger::new, "wok_infantry_formation_supply");
    }

    public int remaining(UUID current, String key, int budget) {
        if (budget < 0) return Integer.MAX_VALUE;
        return Math.max(0, budget - (current.equals(session) ? spent.getOrDefault(key, 0) : 0));
    }

    public void consume(UUID current, String key, int budget, int points) {
        if (budget < 0 || points == 0) return;
        if (points < 0 || points > remaining(current, key, budget)) throw new IllegalArgumentException("编制点数不足");
        if (!current.equals(session)) {
            spent.clear();
            session = current;
        }
        spent.merge(key, points, Math::addExact);
        setDirty();
    }

    @Override public CompoundTag save(CompoundTag tag) {
        if (session != null) tag.putUUID("Battle", session);
        CompoundTag totals = new CompoundTag();
        spent.forEach(totals::putInt);
        tag.put("Spent", totals);
        return tag;
    }

    public static FormationSupplyLedger load(CompoundTag tag) {
        var result = new FormationSupplyLedger();
        if (tag.hasUUID("Battle")) result.session = tag.getUUID("Battle");
        CompoundTag totals = tag.getCompound("Spent");
        totals.getAllKeys().forEach(key -> result.spent.put(key, Math.max(0, totals.getInt(key))));
        return result;
    }
}
