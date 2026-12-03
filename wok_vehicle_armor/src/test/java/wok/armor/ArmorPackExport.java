package wok.armor;

import com.google.gson.JsonObject;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

public final class ArmorPackExport {
    private static final Set<String> TACZ_HEAT = Set.of("tacz:rpg7", "tacz:rpg_rocket");
    private static final Set<String> SBW_HEAT = Set.of("superbwarfare:medium_anti_ground_missile",
        "superbwarfare:large_anti_ground_missile", "superbwarfare:extra_large_anti_ground_missile");
    private static final String DATA_PATH = "data/" + WokArmor.ID + "/";

    public static void main(String[] args) throws IOException {
        if (args.length != 4) throw new IllegalArgumentException("<seed JSON> <catalog JSON> <resources> <example ZIP>");
        List<JsonObject> seed = ConfigFiles.defaults(Files.readString(Path.of(args[0])), Files.readString(Path.of(args[1])));
        Profiles stock = Profiles.parseSplit(seed.get(0).toString(), seed.get(1).toString(), seed.get(2).toString());
        Map<String, JsonObject> files = files(stock);
        Path resources = Path.of(args[2]);
        for (var entry : files.entrySet()) {
            Path file = resources.resolve(entry.getKey());
            Files.createDirectories(file.getParent());
            Files.writeString(file, format(entry.getValue()));
        }
        String samplePath = path(ArmorData.VEHICLES, "superbwarfare:m_1a_2");
        JsonObject sample = files.get(samplePath).deepCopy();
        JsonObject limits = new JsonObject();
        limits.addProperty("turret", 100);
        limits.addProperty("leftWheel", 100);
        limits.addProperty("rightWheel", 100);
        limits.addProperty("mainEngine", 150);
        limits.addProperty("subEngine", 150);
        sample.add("partHealth", limits);
        JsonObject multipliers = new JsonObject();
        multipliers.addProperty("front", 0.5);
        multipliers.addProperty("rear", 1.5);
        sample.add("damageMultipliers", multipliers);
        files.put(samplePath, sample);
        export(Path.of(args[3]), files);
    }

    private static Map<String, JsonObject> files(Profiles stock) {
        Map<String, JsonObject> files = new TreeMap<>();
        JsonObject settings = new JsonObject();
        settings.addProperty("enabled", stock.enabled);
        settings.addProperty("debug", stock.debug);
        files.put(DATA_PATH + ArmorData.SETTINGS, settings);
        stock.vehicles.forEach((id, profile) -> {
            JsonObject file = ConfigFiles.JSON.toJsonTree(profile).getAsJsonObject();
            file.remove("partHealth");
            file.remove("damageMultipliers");
            files.put(path(ArmorData.VEHICLES, id), file);
        });
        stock.taczGuns.forEach((id, round) -> files.put(path(ArmorData.TACZ_GUNS, id), ammo(round, TACZ_HEAT.contains(id))));
        stock.taczAmmo.forEach((id, round) -> files.put(path(ArmorData.TACZ_AMMO, id), ammo(round, TACZ_HEAT.contains(id))));
        stock.sbwVehicles.forEach((id, rounds) -> {
            JsonObject vehicle = new JsonObject();
            JsonObject ammunition = new JsonObject();
            new TreeMap<>(rounds).forEach((key, round) -> ammunition.add(key, ammo(round, SBW_HEAT.contains(key))));
            vehicle.add("ammunition", ammunition);
            files.put(path(ArmorData.SBW_VEHICLES, id), vehicle);
        });
        return files;
    }

    private static String path(String directory, String id) {
        return DATA_PATH + directory + "/" + id.replace(':', '/') + ".json";
    }

    private static JsonObject ammo(Profiles.Ammo round, boolean heat) {
        JsonObject rule = ConfigFiles.JSON.toJsonTree(round).getAsJsonObject();
        rule.addProperty("type", heat ? "heat" : "ap");
        return rule;
    }

    private static String format(JsonObject file) {
        return ConfigFiles.JSON.toJson(file) + "\n";
    }

    private static void export(Path destination, Map<String, JsonObject> files) throws IOException {
        Path directory = Files.createDirectories(destination.toAbsolutePath().getParent());
        Path staged = Files.createTempFile(directory, ".armor-pack-", ".zip");
        try {
            try (var zip = new ZipOutputStream(Files.newOutputStream(staged))) {
                write(zip, "pack.mcmeta", "{\"pack\":{\"pack_format\":15,\"description\":\"WOK example AP and HEAT armor profiles\"}}\n");
                for (var entry : files.entrySet()) write(zip, entry.getKey(), format(entry.getValue()));
            }
            try {
                Files.move(staged, destination, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException ignored) {
                Files.move(staged, destination, StandardCopyOption.REPLACE_EXISTING);
            }
        } finally {
            Files.deleteIfExists(staged);
        }
    }

    private static void write(ZipOutputStream zip, String path, String text) throws IOException {
        zip.putNextEntry(new ZipEntry(path));
        zip.write(text.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }
}
