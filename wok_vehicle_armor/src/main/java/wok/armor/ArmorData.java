package wok.armor;

import com.google.gson.JsonObject;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeMap;
import java.util.WeakHashMap;
import java.util.function.Function;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.SimplePreparableReloadListener;
import net.minecraft.util.profiling.ProfilerFiller;
import net.minecraftforge.event.AddReloadListenerEvent;

final class ArmorData extends SimplePreparableReloadListener<ArmorData.Snapshot> {
    static final String DIRECTORY = "armor/";
    static final String VEHICLES = DIRECTORY + "vehicles";
    static final String TACZ_GUNS = DIRECTORY + "tacz/guns";
    static final String TACZ_AMMO = DIRECTORY + "tacz/ammunition";
    static final String SBW_VEHICLES = DIRECTORY + "sbw/vehicles";
    static final String SETTINGS = DIRECTORY + "settings.json";
    private static final Map<ResourceManager, Snapshot> SNAPSHOTS = Collections.synchronizedMap(new WeakHashMap<>());

    record Snapshot(Profiles profiles, Map<String, Integer> sources) {}

    static void register(AddReloadListenerEvent event) {
        event.addListener(new ArmorData());
    }

    static Snapshot active(MinecraftServer server) {
        return server == null ? null : snapshot(server.m_177941_());
    }

    static Snapshot snapshot(ResourceManager manager) {
        return SNAPSHOTS.get(manager);
    }

    @Override
    protected Snapshot m_5944_(ResourceManager manager, ProfilerFiller profiler) {
        Map<String, Integer> sources = new TreeMap<>();
        ResourceLocation id = new ResourceLocation(WokArmor.ID, SETTINGS);
        Resource settingsResource = manager.m_213713_(id)
            .orElseThrow(() -> new IllegalArgumentException("Missing armor data " + id));
        var settings = read(id, settingsResource, sources, Profiles::settings);
        var vehicles = rules(manager, VEHICLES, sources, Profiles::vehicle);
        var taczGuns = rules(manager, TACZ_GUNS, sources, Profiles::typedAmmo);
        var taczAmmo = rules(manager, TACZ_AMMO, sources, Profiles::typedAmmo);
        var sbwVehicles = rules(manager, SBW_VEHICLES, sources, Profiles::mountedAmmo);
        return new Snapshot(new Profiles(settings, vehicles, taczGuns, taczAmmo, sbwVehicles), Collections.unmodifiableMap(sources));
    }

    private static <T> Map<String, T> rules(ResourceManager manager, String directory, Map<String, Integer> sources,
                                           Function<JsonObject, T> parser) {
        Map<String, T> result = new LinkedHashMap<>();
        var files = manager.m_214159_(directory, id -> WokArmor.ID.equals(id.m_135827_()) && id.m_135815_().endsWith(".json"));
        for (var entry : files.entrySet()) {
            ResourceLocation id = entry.getKey();
            Resource resource = entry.getValue();
            String path = id.m_135815_();
            String relative = path.substring(directory.length() + 1, path.length() - ".json".length());
            int slash = relative.indexOf('/');
            if (slash <= 0 || slash == relative.length() - 1) {
                throw new IllegalArgumentException(id + " from " + resource.m_215506_() + " requires <namespace>/<name>.json");
            }
            String key = relative.substring(0, slash) + ":" + relative.substring(slash + 1);
            if (!Profiles.registryId(key)) {
                throw new IllegalArgumentException(id + " from " + resource.m_215506_() + " has invalid registry ID " + key);
            }
            result.put(key, read(id, resource, sources, parser));
        }
        return result;
    }

    private static <T> T read(ResourceLocation id, Resource resource, Map<String, Integer> sources, Function<JsonObject, T> parser) {
        String source = resource.m_215506_();
        try (var input = resource.m_215507_()) {
            T rule = Profiles.parseFile(new String(input.readAllBytes(), StandardCharsets.UTF_8), id + " from " + source, parser);
            sources.merge(source, 1, Integer::sum);
            return rule;
        } catch (IOException e) {
            throw new IllegalArgumentException("Unable to read " + id + " from " + source, e);
        }
    }

    @Override
    protected void m_5787_(Snapshot prepared, ResourceManager manager, ProfilerFiller profiler) {
        // Minecraft selects this resource manager only after the whole reload has succeeded.
        SNAPSHOTS.put(manager, prepared);
    }
}
