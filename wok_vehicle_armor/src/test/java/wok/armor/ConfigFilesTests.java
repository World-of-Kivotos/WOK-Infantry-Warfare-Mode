package wok.armor;

import com.google.gson.*;
import java.nio.file.*;
import java.util.*;

public final class ConfigFilesTests {
    private static int assertions;

    private static void ok(boolean value, String message) {
        assertions++;
        if (!value) throw new AssertionError(message);
    }

    public static void main(String[] args) throws Exception {
        String defaults = Files.readString(Path.of(args[0]));
        String catalog = Files.readString(Path.of(args[1]));
        Path destination = Path.of(args[2]);
        if (args.length > 3 && args[3].equals("migrate")) {
            Profiles actual = ConfigFiles.load(destination, defaults, catalog);
            System.out.printf("Vehicles: %d, TaCZ guns: %d, TaCZ ammo: %d, SBW pairs: %d%n",
                actual.vehicles.size(), actual.taczGuns.size(), actual.taczAmmo.size(), actual.sbwRuleCount());
            return;
        }
        Path fresh = Files.createTempDirectory(destination, "armor-v2-fresh-");
        Profiles seeded = ConfigFiles.load(fresh, defaults, catalog);
        ok(seeded.vehicles.size() == 43, "vehicle defaults preserved");
        ok(seeded.sbwRule("superbwarfare:m_1a_2", "superbwarfare:large_shell_ap").penetrationMm() == 550,
            "default M1A2 AP migration");
        ok(seeded.sbwRule("superbwarfare:m_1a_2", "superbwarfare:large_shell_he").blastPenetrationMm() == 35,
            "default M1A2 HE explosion migration");
        ok(seeded.taczRule("unknown:test", "tacz:556x45").penetrationMm() == 15, "TaCZ ammo fallback");
        ok(seeded.taczRule("unknown:gun", "unknown:ammo") == null, "unknown TaCZ falls back");
        ok(seeded.sbwRule("", "superbwarfare:large_shell_ap") == null, "SBW handheld falls back");
        ok(seeded.sbwRule("superbwarfare:m_1a_2", "unknown:ammo") == null, "SBW unmatched pair falls back");

        Path config = Files.createTempDirectory(destination, "armor-v2-migration-");
        Path dir = Files.createDirectory(config.resolve(ConfigFiles.DIRECTORY));
        String[] legacy = {
            """
            {"schemaVersion":1,"debug":true,"partRepairMultiplier":0.15,
             "vehicles":{"superbwarfare:m_1a_2":{"hull":{"front":987.25},"hullDamageMultiplier":0.8}}}
            """,
            """
            {"schemaVersion":1,"ammunition":{"tacz:gun:tacz:test":{"penetrationMm":0,"damageMultiplier":4},
                "tacz:ammo:tacz:556x45":{"penetrationMm":12.75},"tacz:default":{"penetrationMm":50}}}
            """,
            """
            {"schemaVersion":1,"ammunition":{"sbw:ammo:sbw:test":{"penetrationMm":30},
                "sbw:gun:weapon.one":{"penetrationMm":80},"sbw:gun:weapon.two":{"penetrationMm":100}}}
            """
        };
        String customCatalog = """
            [{"vehicle":"sbw:one","ammo":"sbw:test","name":"weapon.one","projectile":""},
             {"vehicle":"sbw:two","ammo":"sbw:test","name":"weapon.two","projectile":""},
             {"vehicle":"sbw:ambiguous","ammo":"sbw:test","name":"weapon.one","projectile":""},
             {"vehicle":"sbw:ambiguous","ammo":"sbw:test","name":"weapon.two","projectile":""}]
            """;
        for (int i = 0; i < legacy.length; i++) Files.writeString(dir.resolve(ConfigFiles.NAMES.get(i)), legacy[i]);
        Profiles migrated = ConfigFiles.load(config, defaults, customCatalog);
        ok(migrated.vehicles.get("superbwarfare:m_1a_2").ap().hull().front() == 987.25, "edited armor preserved");
        ok(migrated.debug, "debug setting preserved");
        ok(migrated.taczRule("tacz:test", "tacz:556x45").penetrationMm() == 0, "zero gun override wins");
        ok(migrated.taczRule("tacz:other", "tacz:556x45").penetrationMm() == 12.75, "edited TaCZ ammo preserved");
        ok(migrated.sbwRule("sbw:one", "sbw:test").penetrationMm() == 80, "pair one independent");
        ok(migrated.sbwRule("sbw:two", "sbw:test").penetrationMm() == 100, "pair two independent");
        ok(migrated.sbwRule("sbw:ambiguous", "sbw:test") == null, "migration leaves conflicts unconfigured");
        Path backup = dir.resolve("backup-schema-1");
        for (int i = 0; i < legacy.length; i++) {
            ok(Files.readString(backup.resolve(ConfigFiles.NAMES.get(i))).equals(legacy[i]), "exact backup " + i);
        }
        ok(Files.readString(backup.resolve("migration-report.txt")).contains("sbw:ambiguous / sbw:test"), "conflict reported");
        Path armor = dir.resolve("vehicle-armor.json");
        String armorBefore = Files.readString(armor);
        ok(!armorBefore.contains("DamageMultiplier") && !armorBefore.contains("partRepairMultiplier"), "obsolete multipliers removed");
        ConfigFiles.load(config, defaults, customCatalog);
        ok(Files.readString(armor).equals(armorBefore), "reloading does not rewrite schema 2");
        Path tacz = dir.resolve("tacz-penetration.json");
        for (String invalid : List.of(
                "{\"schemaVersion\":2,\"guns\":{},\"ammunition\":{\"tacz:556x45\":{\"penetrationMm\":-1}}}",
                "{\"schemaVersion\":2,\"guns\":{},\"ammunition\":{\"tacz:556x45\":{\"penetrationMm\":1e309}}}",
                "{\"schemaVersion\":2,\"guns\":{},\"ammunition\":{\"tacz:556x45\":{\"penetratonMm\":100}}}",
                "{\"schemaVersion\":2,\"guns\":{},\"ammunition\":{\"tacz:556x45\":{\"penetrationMm\":null}}}")) {
            Files.writeString(tacz, invalid);
            try {
                ConfigFiles.load(config, defaults, customCatalog);
                throw new AssertionError("Invalid file accepted");
            } catch (IllegalArgumentException e) {
                ok(e.getMessage().contains("tacz-penetration.json"), "failed reload identifies file");
                ok(migrated.taczRule("tacz:test", "tacz:556x45").penetrationMm() == 0, "previous snapshot survives");
                ok(Files.readString(armor).equals(armorBefore), "failure leaves other files untouched");
            }
        }
        System.out.println("PASS: " + assertions + " config assertions (migration, matching, validation and backups).");
    }
}
