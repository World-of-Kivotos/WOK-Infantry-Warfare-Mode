package com.wok.infantry.ammo;

import com.wok.infantry.configtransfer.CatalogArchive;
import com.wok.infantry.formation.*;
import com.wok.infantry.loadout.LoadoutConfigData;
import net.minecraft.nbt.CompoundTag;
import org.junit.jupiter.api.Test;
import java.util.Map;
import java.util.UUID;
import static org.junit.jupiter.api.Assertions.*;

class FormationResupplyTest {
    @Test void independentSidesPersistSpendAcrossRestartsAndBudgetChanges() {
        var ledger = new FormationSupplyLedger();
        var session = UUID.randomUUID();
        ledger.consume(session, "academy/default", 20, 14);
        assertEquals(6, ledger.remaining(session, "academy/default", 20));
        assertThrows(IllegalArgumentException.class, () -> ledger.consume(session, "academy/default", 20, 7));
        var restored = FormationSupplyLedger.load(ledger.save(new CompoundTag()));
        assertEquals(0, restored.remaining(session, "academy/default", 12));
        assertEquals(16, restored.remaining(session, "academy/default", 30));
        assertEquals(20, restored.remaining(session, "caesar/default", 20));
        assertEquals(20, restored.remaining(UUID.randomUUID(), "academy/default", 20));
    }

    @Test void strictTransferPreservesScopedRolesAndPricesWhileLegacyCatalogStillImports() throws Exception {
        var config = FormationConfigData.defaultConfig();
        var legacy = CatalogArchive.create(config, LoadoutConfigData.defaultConfig());
        assertFalse(new String(legacy.encode(), java.nio.charset.StandardCharsets.UTF_8).contains("restrictedClasses"));
        assertDoesNotThrow(() -> CatalogArchive.decode(legacy.encode()));
        var form = config.findFormation("academy","default").orElseThrow();
        form.setSquadRoles("alpha", Map.of("engineer", 2), true);
        form.setSquadRoles("bravo", Map.of("assault", 6, "support", 2), true);
        assertThrows(IllegalArgumentException.class, () -> form.setSquadRoles("bravo", Map.of(), true));
        var key = FormationSupplyPolicy.key("assault","primary","custom/gun");
        form.editSupply().setBudget(80);
        form.editSupply().setPrice(key, false, 7);
        form.editSupply().setPrice(key, true, 20);
        var restored = CatalogArchive.decode(CatalogArchive.create(config, legacy.loadouts()).encode()).formations();
        var again = restored.findFormation("academy","default").orElseThrow();
        assertEquals(2, again.findSquad("alpha").orElseThrow().effectiveCapacity());
        assertEquals(0, again.findSquad("alpha").orElseThrow().classLimit("assault", 8));
        assertEquals(2, again.findSquad("alpha").orElseThrow().classLimit("engineer", 2));
        assertEquals(0, again.findSquad("bravo").orElseThrow().classLimit("engineer", 2));
        assertEquals(7, again.supply().price(key, false, 3));
        assertEquals(20, again.supply().price(key, true, 1));
        assertEquals(-1, restored.findFormation("caesar","default").orElseThrow().supply().budget());
        var edited = FormationClassEditor.apply(restored,"academy","default","engineer","工具兵",3,FormationClassEditAction.UPDATE);
        assertEquals(2, edited.findFormation("academy","default").orElseThrow().findSquad("alpha")
                .orElseThrow().classLimit("engineer", 3));
        assertEquals(0, edited.findFormation("academy","default").orElseThrow().findSquad("bravo")
                .orElseThrow().classLimit("engineer", 3));
    }
}
