package com.wok.vehiclehealth.integration.sbw;

import java.lang.invoke.MethodHandle;
import java.lang.invoke.MethodHandles;
import java.lang.invoke.MethodType;

/** Normalizes the two SBW compute signatures without linking a removed method. */
public final class SbwDamageMethod {
    public static MethodHandle bind(Class<?> modifier, Class<?> entity, Class<?> source)
            throws ReflectiveOperationException {
        MethodHandles.Lookup lookup = MethodHandles.publicLookup();
        MethodHandle result;
        try {
            result = lookup.unreflect(modifier.getMethod("compute", entity, source, float.class));
        } catch (NoSuchMethodException legacy) {
            result = lookup.unreflect(modifier.getMethod("compute", source, float.class));
            result = MethodHandles.dropArguments(result, 1, entity);
        }
        return result.asType(MethodType.methodType(float.class,
                Object.class, Object.class, Object.class, float.class));
    }

    private SbwDamageMethod() { }
}
