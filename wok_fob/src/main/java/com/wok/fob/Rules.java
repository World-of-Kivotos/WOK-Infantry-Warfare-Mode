package com.wok.fob;

final class Rules {
    static final int TICKS = 45 * 20;
    static boolean enabled(boolean enabled, int limit) { return enabled && limit > 0; }
    static boolean supervises(boolean allied, boolean active, boolean leader, boolean commander,
                              boolean allowLeader, boolean allowCommander, double distanceSquared) {
        return allied && active && distanceSquared <= 25 * 25
                && ((leader && allowLeader) || (commander && allowCommander));
    }
    static int due(int ticks, int count) {
        return Math.min(TICKS, Math.max(0, ticks)) * count / TICKS;
    }
    static int firstFree(java.util.Set<Integer> taken) {
        int n=1;
        while (taken.contains(n)) n++;
        return n;
    }
    static String template(String side) {
        return switch (side) {
            case "blue" -> "academy";
            case "red" -> "caesar";
            default -> throw new IllegalArgumentException("未知阵营");
        };
    }
}
