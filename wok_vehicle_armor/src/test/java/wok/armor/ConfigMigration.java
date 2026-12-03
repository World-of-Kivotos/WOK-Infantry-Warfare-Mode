package wok.armor;

import com.google.gson.*;
import java.util.*;

final class ConfigMigration {
    record MountedRound(String vehicle, String ammo, String name, String projectile) {}
    record Result(JsonObject json, List<String> notes) {}
    private static final Gson GSON = new Gson();

    static JsonObject vehicles(JsonObject old) {
        JsonObject result = old.deepCopy();
        result.addProperty("schemaVersion", Profiles.SCHEMA);
        result.remove("partRepairMultiplier");
        for (JsonElement entry : result.getAsJsonObject("vehicles").asMap().values()) {
            JsonObject vehicle = entry.getAsJsonObject();
            for (String field : List.of("hullDamageMultiplier", "componentDamageMultiplier",
                    "trackHullFraction", "partDamageMultipliers")) vehicle.remove(field);
        }
        return result;
    }

    static Result tacz(JsonObject old) {
        JsonObject result = root();
        JsonObject guns = new JsonObject();
        JsonObject ammunition = new JsonObject();
        List<String> notes = new ArrayList<>();
        for (var entry : old.getAsJsonObject("ammunition").entrySet()) {
            String key = entry.getKey();
            if (key.startsWith("tacz:gun:")) {
                guns.add(key.substring("tacz:gun:".length()), cleanRule(entry.getValue()));
            } else if (key.startsWith("tacz:ammo:")) {
                ammunition.add(key.substring("tacz:ammo:".length()), cleanRule(entry.getValue()));
            } else {
                notes.add("TaCZ selector replaced by explicit gun/ammo lookup: " + key);
            }
        }
        result.add("guns", guns);
        result.add("ammunition", ammunition);
        return new Result(result, notes);
    }

    static Result sbw(JsonObject old, List<MountedRound> catalog) {
        JsonObject legacy = old.getAsJsonObject("ammunition");
        List<String> notes = new ArrayList<>();
        Map<String, Map<String, Set<Profiles.Ammo>>> candidates = new TreeMap<>();
        Set<String> used = new HashSet<>();
        for (MountedRound round : catalog) {
            // Preserve the old precedence for each mounted weapon before grouping by vehicle and ammo.
            List<String> keys = new ArrayList<>();
            if (!round.name().isEmpty()) {
                keys.add("sbw:gun:" + round.name() + "|" + round.ammo());
                keys.add("sbw:gun:" + round.name());
            }
            keys.add("sbw:gun:superbwarfare:vehicle_gun|" + round.ammo());
            keys.add("sbw:gun:superbwarfare:vehicle_gun");
            keys.add("sbw:ammo:" + round.ammo());
            if (!round.projectile().isEmpty()) keys.add("entity:" + round.projectile());
            keys.add("sbw:default");
            Set<Profiles.Ammo> values = candidates.computeIfAbsent(round.vehicle(), ignored -> new TreeMap<>())
                .computeIfAbsent(round.ammo(), ignored -> new LinkedHashSet<>());
            // Null records that a weapon previously had no match. Mixed matched/unmatched cases are ambiguous.
            String chosen = keys.stream().filter(legacy::has).findFirst().orElse(null);
            if (chosen != null) used.add(chosen);
            values.add(chosen == null ? null : Profiles.ammo(cleanRule(legacy.get(chosen))));
        }
        JsonObject vehicles = new JsonObject();
        candidates.forEach((vehicle, rounds) -> {
            JsonObject rules = new JsonObject();
            rounds.forEach((ammo, values) -> {
                if (values.size() > 1) {
                    notes.add("Conflicting SBW rules, left unconfigured: " + vehicle + " / " + ammo + " " + values);
                } else {
                    Profiles.Ammo value = values.iterator().next();
                    if (value != null) {
                        JsonObject rule = GSON.toJsonTree(value).getAsJsonObject();
                        rule.remove("type");
                        rules.add(ammo, rule);
                    }
                }
            });
            if (rules.size() > 0) vehicles.add(vehicle, rules);
        });
        for (String selector : legacy.keySet()) {
            if (!used.contains(selector)) notes.add("SBW selector has no selected built-in combination: " + selector);
        }
        JsonObject result = root();
        result.add("vehicles", vehicles);
        return new Result(result, notes);
    }

    private static JsonObject cleanRule(JsonElement value) {
        JsonObject rule = value.getAsJsonObject().deepCopy();
        rule.remove("damageMultiplier");
        rule.remove("blastDamageMultiplier");
        return rule;
    }

    private static JsonObject root() {
        JsonObject root = new JsonObject();
        root.addProperty("schemaVersion", Profiles.SCHEMA);
        return root;
    }
}
