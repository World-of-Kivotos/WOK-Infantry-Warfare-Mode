package com.wok.infantry.formation;

import com.wok.infantry.configtransfer.CatalogArchive;
import java.util.ArrayList;
import java.util.List;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class FormationSupportCooldownTest {
    @Test
    void overridesSurviveCopyExportAndVehicleEditing() {
        var gson = CatalogArchive.GSON;
        var policy = gson.fromJson("""
                {"mode":"allow_list","allowList":["mod:drone","mod:barrage"],
                 "cooldownSeconds":{"mod:drone":420,"mod:barrage":180,"mod:disabled":100}}
                """, FormationSupportPolicy.class);
        var diagnostics = new ArrayList<FormationConfigDiagnostic>();
        policy.normalize("support", diagnostics);
        assertEquals(1, diagnostics.size());
        var edited = policy.copy().withModeAndList(FormationSupportPolicy.Mode.ALLOW_LIST,
                List.of("mod:drone", "mod:barrage", "mod:extra"));
        var restored = gson.fromJson(gson.toJson(edited), FormationSupportPolicy.class);
        assertEquals(8400L, restored.cooldownTicks("mod:drone", 6000));
        assertEquals(3600L, restored.cooldownTicks("mod:barrage", 6000));
        assertEquals(6000L, restored.cooldownTicks("mod:extra", 6000));
        assertFalse(restored.allows("mod:disabled"));
        assertEquals(6000L, restored.cooldownTicks("mod:disabled", 6000));
        var other = new FormationSupportPolicy(FormationSupportPolicy.Mode.ALL, List.of());
        assertEquals(6000L, other.cooldownTicks("mod:drone", 6000));
        assertFalse(gson.toJson(other.copy()).contains("cooldownSeconds"));
    }
}
