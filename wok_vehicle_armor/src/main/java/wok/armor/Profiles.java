package wok.armor;

import com.google.gson.*;
import com.google.gson.stream.JsonReader;
import com.google.gson.stream.JsonToken;
import java.io.IOException;
import java.io.StringReader;
import java.util.*;
import java.util.function.Function;

public final class Profiles {
    public static final int SCHEMA = 2;
    public final boolean enabled;
    public final boolean debug;
    public final Map<String, Vehicle> vehicles;
    public final Map<String, Ammo> taczGuns;
    public final Map<String, Ammo> taczAmmo;
    public final Map<String, Map<String, Ammo>> sbwVehicles;

    record Settings(boolean enabled, boolean debug) {}

    Profiles(Settings settings, Map<String, Vehicle> vehicles, Map<String, Ammo> taczGuns,
             Map<String, Ammo> taczAmmo, Map<String, Map<String, Ammo>> sbwVehicles) {
        enabled = settings.enabled();
        debug = settings.debug();
        this.vehicles = Map.copyOf(vehicles);
        this.taczGuns = Map.copyOf(taczGuns);
        this.taczAmmo = Map.copyOf(taczAmmo);
        this.sbwVehicles = Map.copyOf(sbwVehicles);
    }

    public enum RoundType { AP, HEAT }

    public record Ammo(double penetrationMm, double blastPenetrationMm, boolean angleEffect,
                       double maxEffectiveMultiplier, RoundType type) {
        public double penetration(boolean blast) {
            return blast ? blastPenetrationMm : penetrationMm;
        }
    }

    public record Faces(double front, double left, double right, double rear, double roof, double bottom) {
        public double get(int axis, double sign) {
            return axis == 0 ? (sign > 0 ? left : right) :
                    axis == 1 ? (sign > 0 ? roof : bottom) : (sign > 0 ? front : rear);
        }
    }

    public record Armor(Faces hull, Faces turret, double trackArmorMm) {}

    public record Vehicle(Armor ap, Armor heat, Map<VehiclePartHealth.Part, Float> partHealth, Faces damageMultipliers) {
        public Vehicle {
            partHealth = Map.copyOf(partHealth);
        }

        public Armor armor(RoundType type) {
            return type == RoundType.HEAT ? heat : ap;
        }
    }

    private static final Faces DEFAULT_FACES = new Faces(20, 12, 12, 8, 5, 5);
    static final Faces DEFAULT_DAMAGE_MULTIPLIERS = new Faces(1, 1, 1, 1, 1, 1);
    private static final Armor DEFAULT_ARMOR = new Armor(DEFAULT_FACES, DEFAULT_FACES, 10);
    private static final TypeAdapter<JsonElement> JSON = new Gson().getAdapter(JsonElement.class);

    public Ammo taczRule(String gun, String ammo) {
        Ammo override = taczGuns.get(gun);
        return override != null ? override : taczAmmo.get(ammo);
    }

    public Ammo sbwRule(String vehicle, String ammo) {
        return sbwVehicles.getOrDefault(vehicle, Map.of()).get(ammo);
    }

    public int sbwRuleCount() {
        return sbwVehicles.values().stream().mapToInt(Map::size).sum();
    }

    public static Profiles parseSplit(String vehicles, String tacz, String sbw) {
        record VehicleSeed(Settings settings, Map<String, Vehicle> vehicles) {}
        record TacZSeed(Map<String, Ammo> guns, Map<String, Ammo> ammo) {}
        VehicleSeed armor = parseLegacy(vehicles, "vehicle-armor.json", root -> new VehicleSeed(readSettings(root),
            entries(object(root, "vehicles"), false, Profiles::legacyVehicle)), "enabled", "debug", "partRepairMultiplier", "vehicles");
        TacZSeed guns = parseLegacy(tacz, "tacz-penetration.json", root -> new TacZSeed(
            entries(object(root, "guns"), false, Profiles::ammo), entries(object(root, "ammunition"), false, Profiles::ammo)),
            "guns", "ammunition");
        Map<String, Map<String, Ammo>> mounted = parseLegacy(sbw, "sbw-penetration.json", root ->
            entries(object(root, "vehicles"), false, rules -> entries(rules, true, Profiles::ammo)), "vehicles");
        return new Profiles(armor.settings(), armor.vehicles(), guns.guns(), guns.ammo(), mounted);
    }

    private static <T> T parseLegacy(String json, String filename, Function<JsonObject, T> parser, String... fields) {
        return parseFile(json, filename, root -> {
            if (number(root, "schemaVersion", -1, SCHEMA, SCHEMA) != SCHEMA) {
                throw new IllegalArgumentException("schemaVersion must be " + SCHEMA);
            }
            root.remove("schemaVersion");
            allowed(root, fields);
            return parser.apply(root);
        });
    }

    static Settings settings(JsonObject root) {
        allowed(root, "enabled", "debug");
        return readSettings(root);
    }

    private static Settings readSettings(JsonObject root) {
        return new Settings(bool(root, "enabled", true), bool(root, "debug", false));
    }

    static Map<String, Ammo> mountedAmmo(JsonObject root) {
        allowed(root, "ammunition");
        return entries(object(root, "ammunition"), true, Profiles::typedAmmo);
    }

    static <T> T parseFile(String json, String file, Function<JsonObject, T> parser) {
        try (JsonReader reader = new JsonReader(new StringReader(json))) {
            JsonObject root = JSON.read(reader).getAsJsonObject();
            if (reader.peek() != JsonToken.END_DOCUMENT) throw new IllegalArgumentException("unexpected trailing JSON data");
            return parser.apply(root);
        } catch (RuntimeException | IOException e) {
            throw new IllegalArgumentException(file + ": " + e.getMessage(), e);
        }
    }

    static Ammo ammo(JsonObject rule) {
        allowed(rule, "penetrationMm", "blastPenetrationMm", "angleEffect", "maxEffectiveMultiplier");
        return readAmmo(rule, RoundType.AP);
    }

    static Ammo typedAmmo(JsonObject rule) {
        allowed(rule, "type", "penetrationMm", "blastPenetrationMm", "angleEffect", "maxEffectiveMultiplier");
        JsonElement value = rule.get("type");
        if (value == null) return readAmmo(rule, RoundType.AP);
        if (new JsonPrimitive("ap").equals(value)) return readAmmo(rule, RoundType.AP);
        if (new JsonPrimitive("heat").equals(value)) return readAmmo(rule, RoundType.HEAT);
        throw new IllegalArgumentException("type must be ap or heat");
    }

    private static Ammo readAmmo(JsonObject rule, RoundType type) {
        return new Ammo(number(rule, "penetrationMm", 10, 0, 100000),
            number(rule, "blastPenetrationMm", 0, 0, 100000), bool(rule, "angleEffect", true),
            number(rule, "maxEffectiveMultiplier", 10, 1, 1000), type);
    }

    private static Vehicle legacyVehicle(JsonObject rule) {
        Armor ap = armor(rule, DEFAULT_ARMOR);
        return new Vehicle(ap, ap, Map.of(), null);
    }

    static Vehicle vehicle(JsonObject rule) {
        allowed(rule, "ap", "heat", "partHealth", "damageMultipliers");
        Armor ap = armor(object(rule, "ap"), DEFAULT_ARMOR);
        Armor heat = rule.has("heat") ? armor(object(rule, "heat"), ap) : ap;
        Faces multipliers = rule.has("damageMultipliers")
            ? faces(object(rule, "damageMultipliers"), DEFAULT_DAMAGE_MULTIPLIERS, Double.MAX_VALUE)
            : null;
        return new Vehicle(ap, heat, rule.has("partHealth") ? partHealth(object(rule, "partHealth")) : Map.of(), multipliers);
    }

    private static Map<VehiclePartHealth.Part, Float> partHealth(JsonObject rule) {
        allowed(rule, "turret", "leftWheel", "rightWheel", "mainEngine", "subEngine");
        Map<VehiclePartHealth.Part, Float> limits = new EnumMap<>(VehiclePartHealth.Part.class);
        for (var part : VehiclePartHealth.PARTS) {
            if (!rule.has(part.key())) continue;
            float limit = (float) number(rule, part.key(), 0, 0, Float.MAX_VALUE);
            if (!(limit > 0)) throw new IllegalArgumentException("partHealth." + part.key() + " must be positive");
            limits.put(part, limit);
        }
        return limits;
    }

    private static Armor armor(JsonObject rule, Armor fallback) {
        allowed(rule, "hull", "turret", "trackArmorMm");
        return new Armor(rule.has("hull") ? faces(object(rule, "hull"), fallback.hull, 100000) : fallback.hull,
            rule.has("turret") ? faces(object(rule, "turret"), fallback.turret, 100000) : fallback.turret,
            number(rule, "trackArmorMm", fallback.trackArmorMm, 0, 100000));
    }

    private static Faces faces(JsonObject values, Faces fallback, double max) {
        allowed(values, "front", "left", "right", "rear", "roof", "bottom");
        return new Faces(number(values, "front", fallback.front, 0, max),
            number(values, "left", fallback.left, 0, max), number(values, "right", fallback.right, 0, max),
            number(values, "rear", fallback.rear, 0, max), number(values, "roof", fallback.roof, 0, max),
            number(values, "bottom", fallback.bottom, 0, max));
    }

    static boolean registryId(String id) {
        return id.matches("[a-z0-9_.-]+:[a-z0-9_./-]+");
    }

    static boolean sbwAmmoId(String id) {
        return registryId(id) || id.matches("(?:[0-9]+\\s*)?(?:[@#][a-zA-Z0-9_./:-]+|[a-z0-9_.-]+:[a-z0-9_./-]+)");
    }

    private static <T> Map<String, T> entries(JsonObject source, boolean sbwAmmo, Function<JsonObject, T> parser) {
        Map<String, T> result = new LinkedHashMap<>();
        for (var entry : source.entrySet()) {
            String key = entry.getKey();
            if (!(sbwAmmo ? sbwAmmoId(key) : registryId(key))) {
                throw new IllegalArgumentException("invalid ID " + key);
            }
            try {
                result.put(key, parser.apply(entry.getValue().getAsJsonObject()));
            } catch (RuntimeException e) {
                throw new IllegalArgumentException(key + ": " + e.getMessage(), e);
            }
        }
        return Map.copyOf(result);
    }

    private static JsonObject object(JsonObject source, String key) {
        JsonElement value = source.get(key);
        if (value == null || !value.isJsonObject()) throw new IllegalArgumentException(key + " must be a JSON object");
        return value.getAsJsonObject();
    }

    private static void allowed(JsonObject source, String... names) {
        Set<String> keys = Set.of(names);
        for (String key : source.keySet()) {
            if (!keys.contains(key)) throw new IllegalArgumentException("unknown field " + key);
        }
    }

    private static boolean bool(JsonObject source, String key, boolean fallback) {
        if (!source.has(key)) return fallback;
        JsonElement value = source.get(key);
        if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isBoolean()) {
            throw new IllegalArgumentException(key + " must be a boolean");
        }
        return value.getAsBoolean();
    }

    private static double number(JsonObject source, String key, double fallback, double min, double max) {
        if (!source.has(key)) return fallback;
        JsonElement value = source.get(key);
        if (!value.isJsonPrimitive() || !value.getAsJsonPrimitive().isNumber()) {
            throw new IllegalArgumentException(key + " must be a number");
        }
        double n = value.getAsDouble();
        if (!Double.isFinite(n) || n < min || n > max) {
            throw new IllegalArgumentException(key + " outside " + min + ".." + max);
        }
        return n;
    }
}
