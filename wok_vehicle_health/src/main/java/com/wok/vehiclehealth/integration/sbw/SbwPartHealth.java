package com.wok.vehiclehealth.integration.sbw;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

/** Reads independent SBW 0.8.9.1 part maxima, falling back to 0.8.9 shared maxima. */
public final class SbwPartHealth {
    private record Maxima(MethodHandle left, MethodHandle right, MethodHandle main, MethodHandle sub) { }
    private static final ClassValue<Maxima> MAXIMA = new ClassValue<>() {
        @Override protected Maxima computeValue(Class<?> type) {
            try {
                return new Maxima(bind(type, "getLeftWheelMaxHealth", "getWheelMaxHealth"),
                        bind(type, "getRightWheelMaxHealth", "getWheelMaxHealth"),
                        bind(type, "getMainEngineMaxHealth", "getEngineMaxHealth"),
                        bind(type, "getSubEngineMaxHealth", "getEngineMaxHealth"));
            } catch (ReflectiveOperationException failure) {
                throw new IllegalStateException("Cannot resolve Superb Warfare part maxima", failure);
            }
        }
    };
    public static float leftWheel(Object vehicle) { return read(MAXIMA.get(vehicle.getClass()).left(), vehicle); }
    public static float rightWheel(Object vehicle) { return read(MAXIMA.get(vehicle.getClass()).right(), vehicle); }
    public static float mainEngine(Object vehicle) { return read(MAXIMA.get(vehicle.getClass()).main(), vehicle); }
    public static float subEngine(Object vehicle) { return read(MAXIMA.get(vehicle.getClass()).sub(), vehicle); }
    private static MethodHandle bind(Class<?> type, String modern, String legacy) throws ReflectiveOperationException {
        java.lang.reflect.Method method;
        try { method = type.getMethod(modern); }
        catch (NoSuchMethodException missing) { method = type.getMethod(legacy); }
        return MethodHandles.publicLookup().unreflect(method)
                .asType(MethodType.methodType(float.class, Object.class));
    }
    private static float read(MethodHandle method, Object vehicle) {
        try { return (float) method.invokeExact(vehicle); }
        catch (RuntimeException | Error failure) { throw failure; }
        catch (Throwable failure) { throw new IllegalStateException("Cannot read Superb Warfare part maximum", failure); }
    }
    private SbwPartHealth() { }
}
