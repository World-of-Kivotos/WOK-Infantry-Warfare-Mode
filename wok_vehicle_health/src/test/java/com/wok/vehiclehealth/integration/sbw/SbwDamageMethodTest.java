package com.wok.vehiclehealth.integration.sbw;

import java.lang.invoke.MethodHandle;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SbwDamageMethodTest {
    public static class Legacy {
        int calls;
        public float compute(String source, float raw) { calls++; return raw * 0.5F; }
    }
    public static class Modern {
        int calls;
        Object lastTarget;
        public float compute(Object target, String source, float raw) {
            calls++; lastTarget = target; return raw * 0.25F;
        }
    }
    @Test void legacyCalculationRunsOnceAndKeepsItsResult() throws Throwable {
        Legacy modifier = new Legacy();
        MethodHandle method = SbwDamageMethod.bind(Legacy.class, Object.class, String.class);
        assertEquals(40F, (float) method.invokeExact((Object) modifier, new Object(), (Object) "hit", 80F));
        assertEquals(1, modifier.calls);
    }
    @Test void modernCalculationReceivesTheActualTargetOnce() throws Throwable {
        Modern modifier = new Modern(); Object target = new Object();
        MethodHandle method = SbwDamageMethod.bind(Modern.class, Object.class, String.class);
        assertEquals(20F, (float) method.invokeExact((Object) modifier, target, (Object) "hit", 80F));
        assertSame(target, modifier.lastTarget); assertEquals(1, modifier.calls);
    }
    @Test void unsupportedApiFailsInsteadOfSkippingNativeArmor() {
        assertThrows(NoSuchMethodException.class,
                () -> SbwDamageMethod.bind(Object.class, Object.class, String.class));
    }
}
