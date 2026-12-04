package com.wok.infantry.formation;

import com.wok.infantry.formation.vehicle.VehicleReinforcements;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;

/** A selectable military formation and its server-owned composition rules. */
public final class FormationDefinition {
    public static final int MAX_CLASSES = 64;
    public static final int MAX_SQUADS = FormationValidation.MAX_SQUADS;
    public static final int MAX_VEHICLES = 64;

    private String id = "default";
    private String displayName = "常规编制";
    private String description = "";
    private String icon = "";
    private String category = FormationCategory.INFANTRY.id();
    private boolean enabled = true;
    private int capacity = FormationValidation.MAX_PLAYERS;
    private FormationCapabilityProfile capabilities = new FormationCapabilityProfile();
    private List<FormationClassRule> classes = new ArrayList<>();
    private List<FormationSquadDefinition> squads = new ArrayList<>();
    private List<FormationVehicleDefinition> vehicles = new ArrayList<>();

    public FormationDefinition() {
    }

    public FormationDefinition(String id, String displayName, String description,
                               boolean enabled, int capacity,
                               List<FormationClassRule> classes,
                               List<FormationSquadDefinition> squads,
                               List<FormationVehicleDefinition> vehicles) {
        this(id, displayName, description, FormationCategory.INFANTRY, enabled, capacity,
                new FormationCapabilityProfile(), classes, squads, vehicles);
    }

    public FormationDefinition(String id, String displayName, String description,
                               FormationCategory category, boolean enabled, int capacity,
                               FormationCapabilityProfile capabilities,
                               List<FormationClassRule> classes,
                               List<FormationSquadDefinition> squads,
                               List<FormationVehicleDefinition> vehicles) {
        this(id, displayName, description, "", category, enabled, capacity, capabilities,
                classes, squads, vehicles);
    }

    public FormationDefinition(String id, String displayName, String description, String icon,
                               FormationCategory category, boolean enabled, int capacity,
                               FormationCapabilityProfile capabilities,
                               List<FormationClassRule> classes,
                               List<FormationSquadDefinition> squads,
                               List<FormationVehicleDefinition> vehicles) {
        this.id = id;
        this.displayName = displayName;
        this.description = description;
        this.icon = icon;
        this.category = category == null ? null : category.id();
        this.enabled = enabled;
        this.capacity = capacity;
        this.capabilities = capabilities == null
                ? new FormationCapabilityProfile() : capabilities.copy();
        this.classes = copyClasses(classes);
        this.squads = copySquads(squads);
        this.vehicles = copyVehicles(vehicles);
    }

    public String id() {
        return Objects.requireNonNullElse(id, "");
    }

    public String displayName() {
        return Objects.requireNonNullElse(displayName, id());
    }

    public String description() {
        return Objects.requireNonNullElse(description, "");
    }

    public String icon() {
        return Objects.requireNonNullElse(icon, "");
    }

    public String categoryId() {
        return Objects.requireNonNullElse(category, "");
    }

    public FormationCategory category() {
        return FormationCategory.byId(categoryId()).orElse(null);
    }

    public boolean enabled() {
        return enabled;
    }

    public int capacity() {
        return capacity;
    }

    public FormationCapabilityProfile capabilities() {
        return capabilities == null ? new FormationCapabilityProfile() : capabilities.copy();
    }

    public FormationSupplyPolicy editSupply() {
        return capabilities.editSupply();
    }

    public FormationSupplyPolicy supply() {
        return capabilities.supply();
    }

    public List<FormationClassRule> classes() {
        return List.copyOf(classes == null ? List.of() : classes);
    }

    public List<FormationSquadDefinition> squads() {
        return List.copyOf(squads == null ? List.of() : squads);
    }

    /** Called on a detached copy of the active catalog before atomic publication. */
    public void editVehicle(String slot, FormationVehicleDefinition replacement) {
        var list = new ArrayList<>(vehicles());
        int index = java.util.stream.IntStream.range(0, list.size())
                .filter(i -> list.get(i).id().equals(slot)).findFirst().orElse(-1);
        if (replacement == null) {
            if (capabilities().respawn().mobileSpawnVehicleIds().contains(slot)) {
                throw new IllegalArgumentException("该槽位仍被移动重生规则引用");
            }
            if (index >= 0) list.remove(index);
        } else {
            if (index >= 0) list.set(index, replacement);
            else if (list.size() < MAX_VEHICLES) list.add(replacement);
            else throw new IllegalArgumentException("每个编制最多 64 个载具槽位");
            var caps = capabilities();
            var support = caps.support();
            String supportId = VehicleReinforcements.ID.toString();
            if (replacement.commanderCall() && !support.allows(supportId)) {
                var allowed = new ArrayList<>(support.allowList());
                if (allowed.size() >= FormationSupportPolicy.MAX_SUPPORT_IDS) {
                    throw new IllegalArgumentException("支援白名单已满");
                }
                allowed.add(supportId);
                capabilities.updateSupport(support.withModeAndList(FormationSupportPolicy.Mode.ALLOW_LIST, allowed));
            }
        }
        vehicles = list;
    }

    public List<FormationVehicleDefinition> vehicles() {
        return List.copyOf(vehicles == null ? List.of() : vehicles);
    }

    public Optional<FormationClassRule> findClass(String classId) {
        String normalized = FormationValidation.id(classId, FormationValidation.MAX_ID_LENGTH);
        return normalized == null ? Optional.empty() : classes().stream()
                .filter(rule -> normalized.equals(rule.classId())).findFirst();
    }

    /**
     * The first profession that can absorb every squad slot is the safe fallback/default.
     * Display order is deliberately independent, so a limited squad-leader role may appear first.
     */
    public Optional<FormationClassRule> defaultClass() {
        List<FormationClassRule> configured = classes();
        List<FormationSquadDefinition> configuredSquads = squads().stream().filter(s -> !s.restrictedClasses()).toList();
        return configured.stream().filter(rule -> configuredSquads.stream().allMatch(squad ->
                        squad.classLimit(rule.classId(), rule.squadLimit()) >= squad.capacity()))
                .findFirst().or(() -> configured.stream().findFirst());
    }

    public void setSquadRoles(String callsign, java.util.Map<String, Integer> limits, boolean restricted) {
        FormationSquadDefinition squad = findSquad(callsign)
                .orElseThrow(() -> new IllegalArgumentException("小队呼号不存在"));
        for (var entry : limits.entrySet()) {
            if (findClass(entry.getKey()).isEmpty() || entry.getValue() < 1 || entry.getValue() > squad.capacity()) {
                throw new IllegalArgumentException("兵种不存在或名额超出小队容量：" + entry.getKey());
            }
        }
        var replacement = squad.withLimits(limits, restricted);
        if (restricted && replacement.effectiveCapacity() == 0) {
            throw new IllegalArgumentException("小队至少需要一个可用兵种名额");
        }
        if (!restricted && classes().stream().noneMatch(r -> replacement.classLimit(r.classId(), r.squadLimit()) >= squad.capacity())) {
            throw new IllegalArgumentException("编制默认兵种名额不足以恢复继承");
        }
        squads = new ArrayList<>(squads());
        squads.set(squads.indexOf(squad), replacement);
    }

    public boolean coversSquad(FormationSquadDefinition squad) {
        if (squad.restrictedClasses()) return squad.effectiveCapacity() > 0;
        return defaultClass().filter(rule -> squad.classLimit(rule.classId(), rule.squadLimit()) >= squad.capacity()).isPresent();
    }

    public Optional<FormationSquadDefinition> findSquad(String callsign) {
        String normalized = FormationValidation.callsign(callsign);
        return normalized == null ? Optional.empty() : squads().stream()
                .filter(squad -> normalized.equals(squad.callsign())).findFirst();
    }

    public Optional<FormationVehicleDefinition> findVehicle(String vehicleId) {
        String normalized = FormationValidation.id(vehicleId, FormationValidation.MAX_ID_LENGTH);
        return normalized == null ? Optional.empty() : vehicles().stream()
                .filter(vehicle -> normalized.equals(vehicle.id())).findFirst();
    }

    public FormationDefinition copy() {
        return new FormationDefinition(id(), displayName(), description(), icon(), category(),
                enabled, capacity, capabilities, classes, squads, vehicles);
    }

    boolean normalize(String path, int factionCapacity,
                      List<FormationConfigDiagnostic> diagnostics) {
        String normalizedId = FormationValidation.id(id, FormationValidation.MAX_ID_LENGTH);
        FormationCategory normalizedCategory = FormationCategory.byId(category).orElse(null);
        if (normalizedId == null || normalizedCategory == null) {
            FormationValidation.add(diagnostics,
                    FormationConfigDiagnostic.Kind.REMOVED_INVALID, path,
                    "formation has an invalid id or category");
            return false;
        }
        if (!normalizedId.equals(id)) {
            FormationValidation.add(diagnostics, FormationConfigDiagnostic.Kind.NORMALIZED,
                    path + ".id", "formation id normalized to " + normalizedId);
        }
        id = normalizedId;
        if (!normalizedCategory.id().equals(category)) {
            FormationValidation.add(diagnostics, FormationConfigDiagnostic.Kind.NORMALIZED,
                    path + ".category", "category normalized to " + normalizedCategory.id());
        }
        category = normalizedCategory.id();
        displayName = FormationValidation.displayName(displayName, id,
                path + ".displayName", diagnostics);
        description = FormationValidation.description(description,
                path + ".description", diagnostics);
        icon = FormationValidation.optionalResourceId(icon, path + ".icon", diagnostics);
        capacity = FormationValidation.clamp(capacity, 1,
                Math.max(1, Math.min(FormationValidation.MAX_PLAYERS, factionCapacity)),
                path + ".capacity", diagnostics);

        List<FormationClassRule> normalizedClasses = new ArrayList<>();
        Set<String> classIds = new LinkedHashSet<>();
        if (classes != null) {
            for (int index = 0; index < classes.size(); index++) {
                if (normalizedClasses.size() >= MAX_CLASSES) {
                    FormationValidation.add(diagnostics,
                            FormationConfigDiagnostic.Kind.REMOVED_INVALID,
                            path + ".classes", "extra class rules removed");
                    break;
                }
                FormationClassRule rule = classes.get(index);
                String childPath = path + ".classes[" + index + "]";
                if (rule == null || !rule.normalize(childPath, diagnostics)) {
                    continue;
                }
                if (!classIds.add(rule.classId())) {
                    FormationValidation.add(diagnostics,
                            FormationConfigDiagnostic.Kind.REMOVED_DUPLICATE, childPath,
                            "duplicate class rule removed: " + rule.classId());
                    continue;
                }
                normalizedClasses.add(rule);
            }
        }
        classes = normalizedClasses;

        List<FormationSquadDefinition> normalizedSquads = new ArrayList<>();
        Set<String> squadIds = new LinkedHashSet<>();
        if (squads != null) {
            boolean legacyFive = squads.size() == 5 && squads.stream()
                    .filter(java.util.Objects::nonNull).map(FormationSquadDefinition::callsign)
                    .map(FormationValidation::callsign).collect(java.util.stream.Collectors.toSet())
                    .equals(java.util.Set.of("alpha", "bravo", "charlie", "delta", "echo"));
            for (int index = 0; index < squads.size(); index++) {
                if (normalizedSquads.size() >= MAX_SQUADS) {
                    FormationValidation.add(diagnostics,
                            FormationConfigDiagnostic.Kind.REMOVED_INVALID,
                            path + ".squads", "extra squad definitions removed");
                    break;
                }
                FormationSquadDefinition squad = squads.get(index);
                String childPath = path + ".squads[" + index + "]";
                if (squad == null || !squad.normalize(childPath, classIds, diagnostics, legacyFive)) {
                    continue;
                }
                if (!squadIds.add(squad.callsign())) {
                    FormationValidation.add(diagnostics,
                            FormationConfigDiagnostic.Kind.REMOVED_DUPLICATE, childPath,
                            "duplicate squad removed: " + squad.callsign());
                    continue;
                }
                normalizedSquads.add(squad);
            }
        }
        squads = normalizedSquads;

        List<FormationVehicleDefinition> normalizedVehicles = new ArrayList<>();
        Set<String> vehicleIds = new LinkedHashSet<>();
        if (vehicles != null) {
            for (int index = 0; index < vehicles.size(); index++) {
                if (normalizedVehicles.size() >= MAX_VEHICLES) {
                    FormationValidation.add(diagnostics,
                            FormationConfigDiagnostic.Kind.REMOVED_INVALID,
                            path + ".vehicles", "extra vehicle definitions removed");
                    break;
                }
                FormationVehicleDefinition vehicle = vehicles.get(index);
                String childPath = path + ".vehicles[" + index + "]";
                if (vehicle == null || !vehicle.normalize(childPath, diagnostics)) {
                    continue;
                }
                if (!vehicleIds.add(vehicle.id())) {
                    FormationValidation.add(diagnostics,
                            FormationConfigDiagnostic.Kind.REMOVED_DUPLICATE, childPath,
                            "duplicate vehicle removed: " + vehicle.id());
                    continue;
                }
                normalizedVehicles.add(vehicle);
            }
        }
        vehicles = normalizedVehicles;

        if (capabilities == null) {
            capabilities = new FormationCapabilityProfile();
        }
        capabilities.normalize(path + ".capabilities", vehicleIds, diagnostics);

        if (enabled && (classes.isEmpty() || squads.isEmpty())) {
            enabled = false;
            FormationValidation.add(diagnostics, FormationConfigDiagnostic.Kind.DISABLED, path,
                    "formation disabled because it has no valid classes or squads");
        }
        return true;
    }

    private static List<FormationClassRule> copyClasses(List<FormationClassRule> source) {
        List<FormationClassRule> copy = new ArrayList<>();
        if (source != null) {
            source.stream().filter(Objects::nonNull).map(FormationClassRule::copy)
                    .forEach(copy::add);
        }
        return copy;
    }

    private static List<FormationSquadDefinition> copySquads(
            List<FormationSquadDefinition> source) {
        List<FormationSquadDefinition> copy = new ArrayList<>();
        if (source != null) {
            source.stream().filter(Objects::nonNull).map(FormationSquadDefinition::copy)
                    .forEach(copy::add);
        }
        return copy;
    }

    private static List<FormationVehicleDefinition> copyVehicles(
            List<FormationVehicleDefinition> source) {
        List<FormationVehicleDefinition> copy = new ArrayList<>();
        if (source != null) {
            source.stream().filter(Objects::nonNull).map(FormationVehicleDefinition::copy)
                    .forEach(copy::add);
        }
        return copy;
    }
}
