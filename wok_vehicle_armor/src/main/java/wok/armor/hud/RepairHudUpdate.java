package wok.armor.hud;

import net.minecraft.network.FriendlyByteBuf;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public record RepairHudUpdate(int entityId, UUID target, List<Reading> rows) {
    public static final int FULL = 1000;
    public static final RepairHudUpdate CLEAR = new RepairHudUpdate(-1, new UUID(0, 0), List.of());

    public enum Part {
        LEFT_TRACK, RIGHT_TRACK, TURRET, MAIN_ENGINE, SUB_ENGINE;

        public int mask() { return 1 << ordinal(); }
        public String translationKey() { return "hud.wok_vehicle_armor.repair." + name().toLowerCase(java.util.Locale.ROOT); }
    }

    public record Reading(Part part, int progress) {
        public Reading {
            if (progress < 0 || progress > FULL) throw new IllegalArgumentException("Invalid repair progress " + progress);
        }
    }

    public RepairHudUpdate {
        rows = List.copyOf(rows);
        int seen = 0;
        for (Reading row : rows) {
            int bit = row.part.mask();
            if ((seen & bit) != 0) throw new IllegalArgumentException("Duplicate repair part " + row.part);
            seen |= bit;
        }
    }

    public boolean complete() {
        return !rows.isEmpty() && rows.stream().allMatch(row -> row.progress == FULL);
    }

    public static int progress(float health, float maximum) {
        if (!(maximum > 0) || !(health > 0)) return 0;
        if (health >= maximum) return FULL;
        return Math.min(FULL - 1, (int) ((double) health / maximum * FULL));
    }

    public static void encode(RepairHudUpdate update, FriendlyByteBuf buffer) {
        buffer.writeByte(update.rows.size());
        if (update.rows.isEmpty()) return;
        buffer.writeInt(update.entityId);
        buffer.writeLong(update.target.getMostSignificantBits());
        buffer.writeLong(update.target.getLeastSignificantBits());
        for (Reading row : update.rows) {
            buffer.writeByte(row.part.ordinal());
            buffer.writeShort(row.progress);
        }
    }

    public static RepairHudUpdate decode(FriendlyByteBuf buffer) {
        int count = buffer.readUnsignedByte();
        if (count == 0) return CLEAR;
        Part[] parts = Part.values();
        if (count > parts.length) throw new IllegalArgumentException("Too many repair parts");
        int entityId = buffer.readInt();
        UUID target = new UUID(buffer.readLong(), buffer.readLong());
        List<Reading> rows = new ArrayList<>(count);
        for (int i = 0; i < count; i++) {
            int part = buffer.readUnsignedByte();
            if (part >= parts.length) throw new IllegalArgumentException("Unknown repair part " + part);
            rows.add(new Reading(parts[part], buffer.readUnsignedShort()));
        }
        return new RepairHudUpdate(entityId, target, rows);
    }
}
