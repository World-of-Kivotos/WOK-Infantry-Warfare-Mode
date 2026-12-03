package wok.armor.hud;

import java.util.List;
import java.util.function.IntFunction;

/** Tracks which parts a single player has worked on during one uninterrupted session. */
final class RepairHudSession {
    static final int TIMEOUT_TICKS = 10;
    private static final int UPDATE_INTERVAL = 4;
    private int parts;
    private int sentParts;
    private int sentFullParts;
    private long lastStroke;
    private long lastSent;
    private boolean dirty;
    private boolean finished;

    void stroke(int damagedParts, long tick) {
        if (finished && damagedParts != 0) {
            parts = sentParts = sentFullParts = 0;
            finished = false;
        }
        parts |= damagedParts;
        lastStroke = tick;
        dirty = true;
    }

    boolean expired(long tick) {
        return tick < lastStroke || tick - lastStroke >= TIMEOUT_TICKS;
    }

    List<RepairHudUpdate.Reading> next(long tick, IntFunction<List<RepairHudUpdate.Reading>> read) {
        if (!dirty || finished || parts == 0) return null;
        dirty = false;
        List<RepairHudUpdate.Reading> rows = read.apply(parts);
        int fullParts = 0;
        int displayedParts = 0;
        for (var row : rows) {
            int bit = row.part().mask();
            displayedParts |= bit;
            if (row.progress() == RepairHudUpdate.FULL) fullParts |= bit;
        }
        finished = displayedParts == fullParts;
        if (displayedParts != sentParts || fullParts != sentFullParts || finished || tick - lastSent >= UPDATE_INTERVAL) {
            sentParts = displayedParts;
            sentFullParts = fullParts;
            lastSent = tick;
            return rows;
        }
        return null;
    }
}
