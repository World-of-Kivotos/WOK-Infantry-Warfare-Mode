package com.wok.fob;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class RulesTest {
    @Test void disabledAndZeroCapacityFailClosed() {
        assertFalse(Rules.enabled(false,3));
        assertFalse(Rules.enabled(true,0));
        assertTrue(Rules.enabled(true,1));
    }
    @Test void sideOwnsAppearance() {
        assertEquals("academy",Rules.template("blue"));
        assertEquals("caesar",Rules.template("red"));
        assertThrows(IllegalArgumentException.class,()->Rules.template("unknown"));
    }
    @Test void leaderOrCommanderAtBoundary() {
        assertTrue(Rules.supervises(true,true,true,false,true,true,625));
        assertTrue(Rules.supervises(true,true,false,true,true,true,625));
        assertFalse(Rules.supervises(true,true,true,true,true,true,625.01));
        assertFalse(Rules.supervises(false,true,true,true,true,true,1));
        assertFalse(Rules.supervises(true,false,true,true,true,true,1));
        assertFalse(Rules.supervises(true,true,false,false,true,true,1));
        assertFalse(Rules.supervises(true,true,true,false,false,true,1));
        assertFalse(Rules.supervises(true,true,false,true,true,false,1));
    }
    @Test void oneAtATimeWithFinalBeaconOnTick900() {
        int previous=0;
        for(int t=1;t<=900;t++){
            int placed=Rules.due(t,239);
            assertTrue(placed==previous || placed==previous+1);
            assertEquals(t==900,placed==239);
            previous=placed;
        }
        assertEquals(119,Rules.due(450,239));
    }
}
