package wok.armor;

import com.google.gson.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;
import java.util.jar.JarFile;

/** Builds the migration catalog from the exact SBW JAR this pack uses. */
public final class MountedRoundCatalog {
    public static void main(String[] args) throws IOException {
        String prefix = "data/superbwarfare/sbw/vehicles/";
        Set<ConfigMigration.MountedRound> rounds = new LinkedHashSet<>();
        try (JarFile jar = new JarFile(args[0])) {
            for (var entry : jar.stream().filter(e -> e.getName().startsWith(prefix)
                    && e.getName().endsWith(".json")).sorted(Comparator.comparing(e -> e.getName())).toList()) {
                String vehicle = "superbwarfare:" + entry.getName().substring(prefix.length(), entry.getName().length() - 5);
                try (var reader = new InputStreamReader(jar.getInputStream(entry), StandardCharsets.UTF_8)) {
                    JsonObject definition = JsonParser.parseReader(reader).getAsJsonObject();
                    if (definition.get("Weapons") instanceof JsonObject weapons) {
                        for (var element : weapons.asMap().values()) {
                            if (element instanceof JsonObject weapon) {
                                JsonElement ammo = weapon.get("AmmoType");
                                if (ammo instanceof JsonArray list) {
                                    for (var round : list) add(rounds, vehicle, weapon, round);
                                } else if (ammo != null) add(rounds, vehicle, weapon, ammo);
                            }
                        }
                    }
                }
            }
        }
        if (rounds.isEmpty()) throw new IllegalStateException("No SBW mounted ammunition definitions found");
        Files.writeString(Path.of(args[1]), ConfigFiles.JSON.toJson(rounds) + "\n");
        System.out.println("SBW catalog: " + rounds.size() + " mounted weapon/ammunition entries.");
    }

    private static void add(Set<ConfigMigration.MountedRound> rounds, String vehicle, JsonObject weapon, JsonElement entry) {
        String name = string(weapon, "Name", "");
        String projectile = string(weapon, "Projectile", "superbwarfare:projectile");
        String ammo;
        if (entry instanceof JsonObject options) {
            ammo = string(options, "Ammo", "");
            if (options.get("Override") instanceof JsonObject override) {
                name = string(override, "Name", name);
                projectile = string(override, "Projectile", projectile);
            }
            projectile = string(options, "Projectile", projectile);
        } else if (entry.isJsonPrimitive() && entry.getAsJsonPrimitive().isString()) {
            ammo = entry.getAsString().trim();
        } else return;
        if (Profiles.sbwAmmoId(ammo)) {
            rounds.add(new ConfigMigration.MountedRound(vehicle, ammo, name, projectile));
        }
    }

    private static String string(JsonObject obj, String key, String fallback) {
        JsonElement value = obj.get(key);
        return value != null && value.isJsonPrimitive() && value.getAsJsonPrimitive().isString()
            ? value.getAsString().trim() : fallback;
    }
}
