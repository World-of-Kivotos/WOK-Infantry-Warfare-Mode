package wok.armor;

import com.atsuishio.superbwarfare.tools.OBB;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import net.minecraft.server.packs.FilePackResources;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.resources.MultiPackResourceManager;
import net.minecraft.server.packs.resources.SimpleReloadInstance;
import net.minecraft.util.Unit;
import static wok.armor.Profiles.RoundType.AP;
import static wok.armor.Profiles.RoundType.HEAT;

public final class ArmorDataTests {
    private static int assertions;

    public static void main(String[] args) throws Exception {
        Path defaults = Path.of(args[0]);
        Path example = Path.of(args[1]);
        Path override = Files.createTempDirectory(defaults.getParent(), "armor-pack-test-");
        Path rules = Files.createDirectories(override.resolve("data/wok_vehicle_armor/armor"));
        ArmorData listener = new ArmorData();
        try (var original = manager(defaults, null)) {
            var baseline = listener.m_5944_(original, null);
            listener.m_5787_(baseline, original, null);
            ok(baseline.profiles().vehicles.size() == 43, "bundled armor available");
            ok(baseline.profiles().taczRule("tacz:rpg7", "tacz:556x45").type() == HEAT, "RPG gun marked HEAT");
            ok(baseline.profiles().taczRule("tacz:other", "tacz:rpg_rocket").type() == HEAT, "RPG ammo marked HEAT");
            ok(baseline.profiles().sbwRule("superbwarfare:a_10a", "superbwarfare:large_anti_ground_missile").type() == HEAT,
                "SBW anti-ground missile marked HEAT");
            int fileCount = 1 + baseline.profiles().vehicles.size() + baseline.profiles().taczGuns.size()
                + baseline.profiles().taczAmmo.size() + baseline.profiles().sbwVehicles.size();
            ok(baseline.sources().equals(Map.of("base", fileCount)), "default source and counts reported");
            write(rules, "settings.json", "{\"enabled\": false, \"debug\": true}");
            var armorOverride = """
                {"ap":{"hull":{"front":120,"left":40},"turret":{"front":200},"trackArmorMm":30},
                 "heat":{"hull":{"front":250},"turret":{"front":400},"trackArmorMm":0},
                 "partHealth":{"turret":150,"mainEngine":220.5},
                 "damageMultipliers":{"front":0.5,"rear":1.5,"bottom":0}}
                """;
            write(rules, "vehicles/superbwarfare/m_1a_2.json", armorOverride);
            write(rules, "vehicles/vvp/bmp_2.json", "{\"ap\": {\"trackArmorMm\": 27}}");
            write(rules, "tacz/guns/tacz/rpg7.json", """
                {"type":"heat","penetrationMm":0,"blastPenetrationMm":300}
                """);
            write(rules, "tacz/ammunition/test/round.json", """
                {"penetrationMm":180,"blastPenetrationMm":90}
                """);
            write(rules, "sbw/vehicles/superbwarfare/m_1a_2.json", """
                {"ammunition":{"@RifleAmmo":{"type":"ap","penetrationMm":12}}}
                """);
            for (String legacy : List.of("vehicle-armor.json", "tacz-penetration.json", "sbw-penetration.json")) {
                write(rules, legacy, "malformed legacy file");
            }
            try (var updated = manager(defaults, override)) {
                var prepared = listener.m_5944_(updated, null);
                ok(ArmorData.snapshot(updated) == null, "preparation does not publish any rules");
                listener.m_5787_(prepared, updated, null);
                ok(ArmorData.snapshot(original) == baseline, "candidate resource manager does not replace server's previous data");
                Profiles profiles = ArmorData.snapshot(updated).profiles();
                var tank = profiles.vehicles.get("superbwarfare:m_1a_2");
                var front = new RayMath.Entry(0, 1, 2, 1);
                var left = new RayMath.Entry(0, 1, 0, 1);
                ok(profiles.vehicles.size() == 44 && !tank.equals(baseline.profiles().vehicles.get("superbwarfare:m_1a_2")),
                    "override updates one car and adds the third-party car");
                ok(profiles.vehicles.get("superbwarfare:t_90a").equals(baseline.profiles().vehicles.get("superbwarfare:t_90a")),
                    "other vehicles retain their armor profiles");
                ok(profiles.vehicles.get("vvp:bmp_2").heat().trackArmorMm() == 27, "namespace comes from the filename path");
                ok(tank.partHealth().equals(Map.of(VehiclePartHealth.Part.TURRET, 150f, VehiclePartHealth.Part.MAIN_ENGINE, 220.5f)),
                    "health overrides are sparse and independent of AP or HEAT");
                ok(profiles.vehicles.get("vvp:bmp_2").partHealth().isEmpty(), "existing armor file uses native SBW limits");
                ok(tank.damageMultipliers().equals(new Profiles.Faces(.5, 1, 1, 1.5, 1, 0)),
                    "sparse direction settings preserve defaults and explicit zero");
                ok(profiles.vehicles.get("vvp:bmp_2").damageMultipliers() == null,
                    "previous datapacks omit directional multipliers and use the existing damage calculation");
                for (String multipliers : List.of("{}", "{\"front\":1}")) {
                    var explicit = Profiles.parseFile("{\"ap\":{},\"damageMultipliers\":" + multipliers + "}",
                        "test:vehicle", Profiles::vehicle);
                    ok(Profiles.DEFAULT_DAMAGE_MULTIPLIERS.equals(explicit.damageMultipliers()),
                        "an explicit neutral directional configuration still uses global damage");
                }
                ok(!profiles.enabled && profiles.debug, "world-level flags loaded");
                ok(prepared.sources().equals(Map.of("base", fileCount - 4, "override", 6)), "effective sources counted and old aggregates ignored");
                double ap = DamageEngine.thickness(tank, AP, OBB.Part.BODY, front);
                double heat = DamageEngine.thickness(tank, HEAT, OBB.Part.BODY, front);
                ok(RayMath.penetrates(180, ap) && !RayMath.penetrates(180, heat), "same pen, different plate type");
                ok(!RayMath.penetrates(180, RayMath.effective(ap, .5, true, 10)), "existing AP angle effect");
                ok(!RayMath.penetrates(300, RayMath.effective(heat, .5, true, 10)), "existing HEAT angle effect");
                ok(DamageEngine.thickness(tank, HEAT, OBB.Part.BODY, left) == 40, "missing HEAT face falls back to AP");
                ok(DamageEngine.thickness(tank, AP, OBB.Part.TURRET, front) == 200, "AP turret independent");
                ok(DamageEngine.thickness(tank, HEAT, OBB.Part.TURRET, front) == 400, "HEAT turret independent");
                ok(DamageEngine.thickness(tank, AP, OBB.Part.WHEEL_LEFT, front) == 30, "AP tracks independent");
                ok(DamageEngine.thickness(tank, HEAT, OBB.Part.WHEEL_RIGHT, front) == 0, "explicit zero HEAT tracks");
                var gun = profiles.taczRule("tacz:rpg7", "test:round");
                ok(gun.type() == HEAT && !RayMath.penetrates(gun.penetration(false), heat), "zero direct HEAT override wins");
                ok(RayMath.penetrates(gun.penetration(true), heat), "blast uses its own penetration against HEAT");
                ok(profiles.taczRule("test:other", "test:round").type() == AP, "missing type defaults to AP");
                ok(profiles.taczRule("test:other", "test:missing") == null, "missing rules remain missing");
                ok(profiles.sbwRule("superbwarfare:m_1a_2", "@RifleAmmo").penetrationMm() == 12, "SBW virtual ammo name preserved");
                ok(profiles.sbwRule("superbwarfare:m_1a_2", "superbwarfare:large_shell_ap") == null,
                    "higher-priority SBW file replaces the whole vehicle table");
                ok(profiles.sbwRule("superbwarfare:a_10a", "superbwarfare:large_anti_ground_missile").penetrationMm() == 750
                    && profiles.sbwRule("superbwarfare:mi_28", "superbwarfare:large_anti_ground_missile").penetrationMm() == 15,
                    "SBW pair-specific penetration");

                write(rules, "tacz/ammunition/test/round.json", "{\"type\":\"he\"}");
                try (var invalid = manager(defaults, override)) {
                    try {
                        reload(invalid, listener);
                        throw new AssertionError("Unknown round type accepted");
                    } catch (CompletionException e) {
                        String message = e.getCause().getMessage();
                        ok(message.contains("tacz/ammunition/test/round.json") && message.contains("override"),
                            "invalid resource reports file and source");
                    }
                    ok(ArmorData.snapshot(invalid) == null && ArmorData.snapshot(updated).profiles() == profiles,
                        "failure has no effect on active data");
                }
            }
            try (var nextWorld = manager(defaults, null)) {
                var data = listener.m_5944_(nextWorld, null);
                listener.m_5787_(data, nextWorld, null);
                ok(ArmorData.snapshot(nextWorld).profiles().enabled && !data.profiles().vehicles.containsKey("vvp:bmp_2"),
                    "new world loads its own set of rules and switches");
            }
            try (var packaged = new MultiPackResourceManager(PackType.SERVER_DATA,
                    List.of(new FilePackResources("example", example.toFile(), false)))) {
                reload(packaged, listener);
                var data = ArmorData.snapshot(packaged);
                ok(data.sources().equals(Map.of("example", fileCount)), "example ZIP loads directly");
                var exampleTank = data.profiles().vehicles.get("superbwarfare:m_1a_2");
                var defaultTank = baseline.profiles().vehicles.get("superbwarfare:m_1a_2");
                ok(exampleTank.ap().equals(defaultTank.ap()) && exampleTank.heat().equals(defaultTank.heat())
                    && exampleTank.partHealth().size() == 5 && exampleTank.partHealth().get(VehiclePartHealth.Part.TURRET) == 100,
                    "example contains five maxima and unchanged armor values");
                ok(exampleTank.damageMultipliers().equals(new Profiles.Faces(.5, 1, 1, 1.5, 1, 1)), "example shows hull damage multipliers");
                var vehicles = new java.util.HashMap<>(data.profiles().vehicles);
                vehicles.put("superbwarfare:m_1a_2", defaultTank);
                ok(vehicles.equals(baseline.profiles().vehicles)
                    && data.profiles().taczGuns.equals(baseline.profiles().taczGuns)
                    && data.profiles().taczAmmo.equals(baseline.profiles().taczAmmo)
                    && data.profiles().sbwVehicles.equals(baseline.profiles().sbwVehicles), "example ZIP contains all default rules");
            }
            for (String invalid : List.of("0", "-1", "1e100", "1e-100", "null", "\"100\"")) {
                try {
                    Profiles.parseFile("{\"ap\":{},\"partHealth\":{\"turret\":" + invalid + "}}", "test:vehicle", Profiles::vehicle);
                    throw new AssertionError("Invalid health accepted: " + invalid);
                } catch (IllegalArgumentException expected) {
                    ok(expected.getMessage().contains("turret"), "invalid maximum identifies turret: " + invalid);
                }
            }
            for (String invalid : List.of("-0.1", "1e309", "null", "\"0.5\"")) {
                try {
                    Profiles.parseFile("{\"ap\":{},\"damageMultipliers\":{\"front\":" + invalid + "}}", "test:vehicle", Profiles::vehicle);
                    throw new AssertionError("Invalid directional multiplier accepted: " + invalid);
                } catch (IllegalArgumentException expected) {
                    ok(expected.getMessage().contains("front"), "bad multiplier identifies the invalid face");
                }
            }
        }
        System.out.println("PASS: " + assertions + " AP/HEAT and server datapack assertions.");
    }

    private static void write(Path root, String path, String json) throws java.io.IOException {
        Path file = root.resolve(path);
        Files.createDirectories(file.getParent());
        Files.writeString(file, json);
    }

    private static void reload(MultiPackResourceManager manager, ArmorData listener) {
        SimpleReloadInstance.m_10815_(manager, List.of(listener), Runnable::run, Runnable::run,
            CompletableFuture.completedFuture(Unit.INSTANCE)).m_7237_().join();
    }

    private static MultiPackResourceManager manager(Path base, Path override) {
        var stock = new PathPackResources("base", base, true);
        return new MultiPackResourceManager(PackType.SERVER_DATA,
            override == null ? List.of(stock) : List.of(stock, new PathPackResources("override", override, false)));
    }

    private static void ok(boolean test, String message) {
        assertions++;
        if (!test) throw new AssertionError(message);
    }
}
