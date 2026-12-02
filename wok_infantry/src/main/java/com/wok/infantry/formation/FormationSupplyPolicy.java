package com.wok.infantry.formation;

import java.util.LinkedHashMap;
import java.util.Map;

/** Per-battle allowance and per-issued-entry point prices for one formation. */
public final class FormationSupplyPolicy {
    public static final int MAX_PRICE = 10_000;
    public static final int MAX_BUDGET = 100_000_000;
    private static final java.util.regex.Pattern ENTRY_KEY = java.util.regex.Pattern.compile(
            "[a-z0-9_.-]{1,64}/[a-z0-9_.-]{1,64}/[a-z0-9_./-]{1,64}");
    private int budget = -1;
    private Map<String, Integer> ammo = new LinkedHashMap<>();
    private Map<String, Integer> quantity = new LinkedHashMap<>();

    public int budget() { return budget; }

    public void setBudget(int points) {
        if (points < -1 || points > MAX_BUDGET) throw new IllegalArgumentException("编制额度超出范围");
        budget = points;
    }

    public static String key(String classId, String slot, String entry) {
        return classId + "/" + slot + "/" + entry;
    }

    public int price(String key, boolean byQuantity, int fallback) {
        return (byQuantity ? quantity : ammo).getOrDefault(key, fallback);
    }

    public void setPrice(String key, boolean byQuantity, int cost) {
        Map<String, Integer> prices = byQuantity ? quantity : ammo;
        if (key == null || !ENTRY_KEY.matcher(key).matches()) throw new IllegalArgumentException("装备条目标识无效");
        if (cost == -1) { prices.remove(key); return; }
        if (cost < 1 || cost > MAX_PRICE) throw new IllegalArgumentException("单价必须为 1–10000，-1 恢复继承");
        prices.put(key, cost);
    }

    public void renameClass(String previous, String replacement) {
        String prefix = previous + "/";
        for (var prices : java.util.List.of(ammo, quantity)) {
            var affected = prices.keySet().stream().filter(key -> key.startsWith(prefix)).toList();
            for (String key : affected) {
                int cost = prices.remove(key);
                if (replacement != null) prices.put(replacement + key.substring(previous.length()), cost);
            }
        }
    }

    public FormationSupplyPolicy copy() {
        var copy = new FormationSupplyPolicy();
        copy.budget = budget;
        copy.ammo = ammo == null ? new LinkedHashMap<>() : new LinkedHashMap<>(ammo);
        copy.quantity = quantity == null ? new LinkedHashMap<>() : new LinkedHashMap<>(quantity);
        return copy;
    }

    void normalize() {
        budget = Math.max(-1, Math.min(MAX_BUDGET, budget));
        ammo = copyPrices(ammo);
        quantity = copyPrices(quantity);
    }

    private static Map<String,Integer> copyPrices(Map<String,Integer> source) {
        Map<String,Integer> copy = new LinkedHashMap<>();
        if (source != null) source.forEach((key, value) -> {
            if (key != null && ENTRY_KEY.matcher(key).matches() && value != null && value > 0 && value <= MAX_PRICE) {
                copy.put(key, value);
            }
        });
        return copy;
    }
}
