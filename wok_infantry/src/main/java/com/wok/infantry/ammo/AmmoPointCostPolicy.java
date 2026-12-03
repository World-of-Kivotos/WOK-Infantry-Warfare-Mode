package com.wok.infantry.ammo;

import net.minecraft.resources.ResourceLocation;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Stable server-side point costs for TaCZ and SBW ammunition descriptors. */
public final class AmmoPointCostPolicy {
    public static final int INTERMEDIATE_ROUND_COST = 1;
    public static final int FULL_POWER_ROUND_COST = 3;
    public static final int EXPLOSIVE_ROUND_COST = 50;

    private static final Pattern PRICE_ENTRY = Pattern.compile(
            "([a-z0-9_.-]+:[a-z0-9/._-]+)\\s*=\\s*([0-9]+)");
    private final Map<ResourceLocation, Integer> overrides;

    private AmmoPointCostPolicy(Map<ResourceLocation, Integer> overrides) {
        this.overrides = overrides;
    }

    public static AmmoPointCostPolicy fromEntries(List<?> entries) {
        return new AmmoPointCostPolicy(parsePrices(entries));
    }

    public static Map<ResourceLocation, Integer> parsePrices(List<?> entries) {
        Map<ResourceLocation, Integer> overrides = new LinkedHashMap<>();
        for (Object value : entries) {
            var entry = parseEntry(value);
            if (entry != null) {
                overrides.put(entry.getKey(), entry.getValue());
            }
        }
        return Collections.unmodifiableMap(overrides);
    }

    public static boolean isValidEntry(Object value) {
        return parseEntry(value) != null;
    }

    private static Map.Entry<ResourceLocation, Integer> parseEntry(Object value) {
        if (!(value instanceof String text)) {
            return null;
        }
        Matcher matcher = PRICE_ENTRY.matcher(text.trim());
        if (!matcher.matches()) {
            return null;
        }
        try {
            int price = Integer.parseInt(matcher.group(2));
            return price > 0 ? Map.entry(ResourceLocation.parse(matcher.group(1)), price) : null;
        } catch (NumberFormatException ignored) {
            return null;
        }
    }

    public int cost(ResourceLocation ammoId) {
        return cost(ammoId, ammoId.toString());
    }

    public int cost(ResourceLocation itemId, String classificationKey) {
        Integer override = overrides.get(itemId);
        return override != null ? override : pointsPerRound(classificationKey);
    }

    public static int pointsPerRound(ResourceLocation ammoId) {
        Objects.requireNonNull(ammoId, "ammoId");
        return pointsPerRound(ammoId.toString());
    }

    static int pointsPerRound(String ammoId) {
        String normalized = Objects.requireNonNull(ammoId, "ammoId")
                .toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
        if (containsAny(normalized, "rpg", "rocket", "missile", "grenade", "40mm",
                "explosive", "warhead", "launcher", "shell", "bomb", "mortar",
                "apfsds", "heatfs", "atgm", "cannon", "20mm", "25mm", "30mm",
                "35mm", "105mm", "120mm", "122mm", "125mm", "155mm", "agm")) {
            return EXPLOSIVE_ROUND_COST;
        }
        if (containsAny(normalized, "762x54", "54r", "308", "762x51", "3006",
                "338", "50bmg", "792x57", "68x51", "heavyammo", "127mm",
                "145mm")) {
            return FULL_POWER_ROUND_COST;
        }
        return INTERMEDIATE_ROUND_COST;
    }

    private static boolean containsAny(String value, String... needles) {
        for (String needle : needles) {
            if (value.contains(needle)) {
                return true;
            }
        }
        return false;
    }
}
