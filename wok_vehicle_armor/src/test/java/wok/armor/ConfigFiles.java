package wok.armor;

import com.google.gson.*;
import java.io.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.util.*;

public final class ConfigFiles {
    public static final String DIRECTORY = "wok-vehicle-armor";
    public static final List<String> NAMES = List.of("vehicle-armor.json", "tacz-penetration.json", "sbw-penetration.json");
    static final Gson JSON = new GsonBuilder().setPrettyPrinting().create();

    static List<JsonObject> defaults(String combined, String mountedRounds) {
        List<JsonObject> split = splitCombined(combined);
        var catalog = Arrays.asList(JSON.fromJson(mountedRounds, ConfigMigration.MountedRound[].class));
        return List.of(ConfigMigration.vehicles(split.get(0)), ConfigMigration.tacz(split.get(1)).json(),
            ConfigMigration.sbw(split.get(2), catalog).json());
    }

    public static Profiles load(Path configDirectory, String defaults, String mountedRounds) throws IOException {
        Path directory = configDirectory.resolve(DIRECTORY);
        Path legacy = configDirectory.resolve("wok-vehicle-armor.json");
        Path backup = directory.resolve("backup-schema-1");
        boolean missing = NAMES.stream().anyMatch(name -> !Files.exists(directory.resolve(name)));
        boolean useCombined = missing && Files.exists(legacy);
        List<JsonObject> split = missing ? splitCombined(useCombined ? Files.readString(legacy) : defaults) : List.of();
        List<ConfigMigration.MountedRound> catalog = Arrays.asList(JSON.fromJson(mountedRounds, ConfigMigration.MountedRound[].class));
        Map<Path, String> replacements = new LinkedHashMap<>();
        Map<Path, byte[]> originals = new LinkedHashMap<>();
        List<String> notes = new ArrayList<>();
        String[] next = new String[NAMES.size()];

        for (int i = 0; i < NAMES.size(); i++) {
            Path file = directory.resolve(NAMES.get(i));
            byte[] original = Files.exists(file) ? Files.readAllBytes(file) : null;
            if (original == null && !missing) throw new IOException("Configuration disappeared during loading: " + file);
            String raw = original == null ? format(split.get(i)) : new String(original, StandardCharsets.UTF_8);
            try {
                JsonObject root = JsonParser.parseString(raw).getAsJsonObject();
                if (!new JsonPrimitive(1).equals(root.get("schemaVersion"))) {
                    next[i] = raw;
                    continue;
                }
                if (i == 0) {
                    next[i] = format(ConfigMigration.vehicles(root));
                } else {
                    ConfigMigration.Result migration = i == 1 ? ConfigMigration.tacz(root) : ConfigMigration.sbw(root, catalog);
                    next[i] = format(migration.json());
                    notes.addAll(migration.notes());
                }
                replacements.put(file, next[i]);
                if (original != null) originals.put(file, original);
            } catch (RuntimeException e) {
                throw new IllegalArgumentException(file.getFileName() + ": " + e.getMessage(), e);
            }
        }

        Profiles result = Profiles.parseSplit(next[0], next[1], next[2]);
        if (!replacements.isEmpty()) {
            Files.createDirectories(directory);
            if (useCombined) originals.put(legacy, Files.readAllBytes(legacy));
            if (!originals.isEmpty()) {
                Files.createDirectories(backup);
                for (var entry : originals.entrySet()) {
                    Path input = entry.getKey();
                    Path saved = backup.resolve(input.getFileName());
                    if (!Files.exists(saved)) write(saved, entry.getValue(), false);
                    if (!Arrays.equals(Files.readAllBytes(saved), entry.getValue())) {
                        throw new IOException("Existing migration backup differs: " + saved);
                    }
                }
                Path report = backup.resolve("migration-report.txt");
                List<String> merged = new ArrayList<>();
                if (Files.exists(report)) merged.addAll(Files.readAllLines(report));
                merged.add("Migrated to schema 2. Original settings are backed up in this directory.");
                merged.addAll(notes);
                String contents = String.join("\n", new LinkedHashSet<>(merged)) + "\n";
                write(report, contents.getBytes(StandardCharsets.UTF_8), Files.exists(report));
            }
            for (var entry : replacements.entrySet()) {
                Path file = entry.getKey();
                byte[] original = originals.get(file);
                if (original != null && !Arrays.equals(original, Files.readAllBytes(file))) {
                    throw new IOException("Configuration changed during migration: " + file);
                }
                write(file, entry.getValue().getBytes(StandardCharsets.UTF_8), original != null);
            }
            if (useCombined) {
                Path archived = configDirectory.resolve("wok-vehicle-armor.legacy-" + UUID.randomUUID() + ".json.bak");
                Files.move(legacy, archived);
            }
        }
        return result;
    }

    private static List<JsonObject> splitCombined(String json) {
        JsonObject combined = JsonParser.parseString(json).getAsJsonObject();
        if (!new JsonPrimitive(1).equals(combined.get("schemaVersion"))) {
            throw new IllegalArgumentException("Legacy configuration must have schemaVersion 1");
        }
        JsonObject vehicles = combined.deepCopy();
        JsonElement removed = vehicles.remove("ammunition");
        if (!vehicles.has("vehicles")) vehicles.add("vehicles", new JsonObject());
        JsonObject tacz = oldAmmoFile();
        JsonObject sbw = oldAmmoFile();
        if (removed != null) for (var entry : removed.getAsJsonObject().entrySet()) {
            String key = entry.getKey();
            if (key.startsWith("tacz:") || key.startsWith("entity:tacz:")) {
                tacz.getAsJsonObject("ammunition").add(key, entry.getValue());
            } else {
                sbw.getAsJsonObject("ammunition").add(key, entry.getValue());
            }
        }
        return List.of(vehicles, tacz, sbw);
    }

    private static JsonObject oldAmmoFile() {
        JsonObject root = new JsonObject();
        root.addProperty("schemaVersion", 1);
        root.add("ammunition", new JsonObject());
        return root;
    }

    private static String format(JsonObject object) {
        return JSON.toJson(object) + "\n";
    }

    private static void write(Path file, byte[] contents, boolean replace) throws IOException {
        Path staged = Files.createTempFile(file.getParent(), ".wok-armor-", ".tmp");
        try {
            Files.write(staged, contents);
            if (replace) {
                try {
                    Files.move(staged, file, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
                } catch (AtomicMoveNotSupportedException ignored) {
                    Files.move(staged, file, StandardCopyOption.REPLACE_EXISTING);
                }
            } else {
                Files.move(staged, file);
            }
        } finally {
            Files.deleteIfExists(staged);
        }
    }

    private ConfigFiles() {}
}
