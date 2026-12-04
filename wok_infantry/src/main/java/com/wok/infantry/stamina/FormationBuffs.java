package com.wok.infantry.stamina;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.logging.LogUtils;
import com.wok.infantry.WokInfantryMod;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraftforge.event.AddReloadListenerEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.io.*;
import java.nio.charset.StandardCharsets;

/** One immutable pair per successful server reload. Missing fields inherit the shipped JSON. */
@Mod.EventBusSubscriber(modid = WokInfantryMod.MOD_ID)
public final class FormationBuffs extends SimplePreparableReloadListener<FormationBuffs.Settings> {
    record Forest(boolean enabled, double speed, float recovery, float heal, int interval) {}
    record Mobile(boolean enabled, double speed, int duration, int resistance, int regeneration) {}
    record Settings(Forest forest, Mobile mobile) {}

    private static final JsonObject FOREST = defaults("forest_ranger");
    private static final JsonObject MOBILE = defaults("mobile_ranger");
    private static volatile Settings current = parse(FOREST, MOBILE);

    static Settings current() { return current; }

    @SubscribeEvent
    public static void register(AddReloadListenerEvent event) {
        event.addListener(new FormationBuffs());
    }

    private static String path(String name) { return "formation_buffs/" + name + ".json"; }

    private static JsonObject defaults(String name) {
        String file = "/data/wok_infantry/" + path(name);
        try (InputStream in = FormationBuffs.class.getResourceAsStream(file)) {
            if (in == null) throw new IllegalStateException("Missing " + file);
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (IOException e) {
            throw new UncheckedIOException(file, e);
        }
    }

    private static JsonObject read(ResourceManager manager, String name) {
        var id = ResourceLocation.fromNamespaceAndPath("wok_infantry", path(name));
        var resource = manager.getResource(id);
        if (resource.isEmpty()) return new JsonObject();
        try (Reader reader = resource.get().openAsReader()) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        } catch (IOException | RuntimeException e) {
            throw new IllegalArgumentException("Invalid " + id + " in " + resource.get().sourcePackId(), e);
        }
    }

    @Override
    protected Settings prepare(ResourceManager manager, ProfilerFiller profiler) {
        return parse(read(manager, "forest_ranger"), read(manager, "mobile_ranger"));
    }

    @Override
    protected void apply(Settings next, ResourceManager manager, ProfilerFiller profiler) {
        current = next;
        LogUtils.getLogger().info("WOK formation buffs loaded: {}", next);
    }

    static Settings parse(JsonObject forest, JsonObject mobile) {
        Forest f;
        try {
            var j = merge(FOREST, forest);
            f = new Forest(enabled(j), number(j,"speed_bonus",0,5),
                    (float) number(j,"stamina_recovery_multiplier",0,10),
                    (float) number(j,"heal_points",0,100), integer(j,"heal_interval_ticks",1,72000));
        } catch (RuntimeException e) {
            throw new IllegalArgumentException(path("forest_ranger") + ": " + e.getMessage(), e);
        }
        try {
            var j = merge(MOBILE, mobile);
            return new Settings(f, new Mobile(enabled(j), number(j,"speed_bonus",0,5),
                    integer(j,"duration_ticks",1,72000), integer(j,"resistance_level",0,5),
                    integer(j,"regeneration_level",0,10)));
        } catch (RuntimeException e) {
            throw new IllegalArgumentException(path("mobile_ranger") + ": " + e.getMessage(), e);
        }
    }

    private static JsonObject merge(JsonObject base, JsonObject overrides) {
        var result = base.deepCopy();
        overrides.entrySet().forEach(entry -> {
            if (!base.has(entry.getKey())) throw new IllegalArgumentException("Unknown field " + entry.getKey());
            result.add(entry.getKey(), entry.getValue());
        });
        return result;
    }

    private static boolean enabled(JsonObject j) {
        JsonElement v = j.get("enabled");
        if (!v.isJsonPrimitive() || !v.getAsJsonPrimitive().isBoolean())
            throw new IllegalArgumentException("enabled must be boolean");
        return v.getAsBoolean();
    }

    private static double number(JsonObject j, String key, int min, int max) {
        JsonElement v = j.get(key);
        if (v.isJsonPrimitive() && v.getAsJsonPrimitive().isNumber()) {
            double n = v.getAsDouble();
            if (Double.isFinite(n) && n >= min && n <= max) return n;
        }
        throw new IllegalArgumentException(key + " must be a number in [" + min + ", " + max + "]");
    }

    private static int integer(JsonObject j, String key, int min, int max) {
        number(j, key, min, max);
        try { return j.get(key).getAsBigDecimal().intValueExact(); }
        catch (ArithmeticException e) { throw new IllegalArgumentException(key + " must be an integer", e); }
    }
}
