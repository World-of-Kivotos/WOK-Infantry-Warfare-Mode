package com.wok.commandersupport.cluster;
import com.google.gson.JsonParser;
import org.junit.jupiter.api.Test;
import java.nio.file.*;
import static org.junit.jupiter.api.Assertions.*;
class ClusterFragmentsTest {
    @Test void damageDecaysAndSolidCoverBlocksIt() {
        assertEquals(48,ClusterFragments.damageAt(0,1));
        assertEquals(24,ClusterFragments.damageAt(3.5,1));
        assertEquals(8,ClusterFragments.damageAt(3.5,1.0/3),.001);
        assertEquals(0,ClusterFragments.damageAt(7,1));
        assertEquals(0,ClusterFragments.damageAt(1,0));
        assertEquals(0,ClusterFragments.damageAt(Double.NaN,1));
    }
    @Test void actualFragmentTypeJoinsExplosionAndBodySpreadWithoutBypassingArmor() throws Exception {
        String id="wok_commander_support:cluster_frag";
        Path root=Path.of("src/main/resources/data");
        for(String p:new String[]{"minecraft/tags/damage_type/is_explosion.json","minecraft/tags/damage_type/bypasses_cooldown.json","wok_body_health/tags/damage_type/explosion_spread.json"}) {
            var tag=JsonParser.parseString(Files.readString(root.resolve(p))).getAsJsonObject();
            assertFalse(tag.get("replace").getAsBoolean());
            assertTrue(tag.getAsJsonArray("values").asList().stream().anyMatch(v->v.getAsString().equals(id)),p);
        }
        assertFalse(Files.exists(root.resolve("minecraft/tags/damage_type/bypasses_armor.json")));
    }
    @Test void warningAndBoundaryAreConsistent() {
        assertEquals(9600,ClusterBomb.COOLDOWN_TICKS);
        assertEquals(200,ClusterBomb.INBOUND_TICKS);
        assertEquals(67,ClusterBomb.DANGER_RADIUS);
        assertEquals(ClusterBomb.AREA_RADIUS+ClusterBomb.FRAGMENT_RADIUS,ClusterBomb.DANGER_RADIUS);
    }
}
