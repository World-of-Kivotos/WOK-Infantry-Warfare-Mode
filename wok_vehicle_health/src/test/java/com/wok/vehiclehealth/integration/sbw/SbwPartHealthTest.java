package com.wok.vehiclehealth.integration.sbw;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SbwPartHealthTest {
    public static class Legacy {
        public float getWheelMaxHealth() { return 130F; }
        public float getEngineMaxHealth() { return 150F; }
    }
    public static class Modern extends Legacy {
        public float getLeftWheelMaxHealth() { return 100F; }
        public float getRightWheelMaxHealth() { return 120F; }
        public float getMainEngineMaxHealth() { return 180F; }
        public float getSubEngineMaxHealth() { return 0F; }
    }
    @Test void legacyPartsUseSharedMaxima() {
        Object v = new Legacy();
        assertEquals(130F, SbwPartHealth.leftWheel(v)); assertEquals(130F, SbwPartHealth.rightWheel(v));
        assertEquals(150F, SbwPartHealth.mainEngine(v)); assertEquals(150F, SbwPartHealth.subEngine(v));
    }
    @Test void modernPartsRemainIndependentAndMissingEngineStaysZero() {
        Object v = new Modern();
        assertEquals(100F, SbwPartHealth.leftWheel(v)); assertEquals(120F, SbwPartHealth.rightWheel(v));
        assertEquals(180F, SbwPartHealth.mainEngine(v)); assertEquals(0F, SbwPartHealth.subEngine(v));
    }
}
