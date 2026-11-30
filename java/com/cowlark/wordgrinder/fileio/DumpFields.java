package com.cowlark.wordgrinder.fileio;

import org.jspecify.annotations.Nullable;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.lang.reflect.ParameterizedType;
import java.util.Map;
import java.util.TreeMap;

/**
 * Shared validation of serialization field annotations.
 */
final class DumpFields
{
    /* Look up the stable saved number on the field declaring the constant. */
    static long enumValue(Enum<?> constant, String path)
    {
        Class<? extends Enum<?>> type = constant.getDeclaringClass();
        try
        {
            DumpableValue annotation = type
                    .getDeclaredField(constant.name())
                    .getAnnotation(DumpableValue.class);
            if (annotation != null)
                return annotation.value();
        }
        catch (NoSuchFieldException e)
        {
            throw new IllegalArgumentException("Cannot read enum constant " + constant.name() + " at " + path, e);
        }
        throw new IllegalArgumentException("Missing @DumpableValue on " + type.getName() + "."
                + constant.name() + " at " + path);
    }

    /* Reject unknown or ambiguous numbers when reading an enum value. */
    static <T> T enumConstant(Class<T> type, long number, String path)
    {
        T result = null;
        for (T constant : type.getEnumConstants())
        {
            if (enumValue((Enum<?>) constant, path) == number)
            {
                if (result != null)
                    throw new IllegalArgumentException("Duplicate enum number at " + path + ": " + number);
                result = constant;
            }
        }

        if (result == null)
            throw new IllegalArgumentException("Unknown enum number at " + path + ": " + number);
        return result;
    }

    static Map<String, Field> fields(Class<?> type)
    {
        Map<String, Field> fields = new TreeMap<>();
        for (Class<?> current = type; current != null; current = current.getSuperclass())
        {
            for (Field field : current.getDeclaredFields())
            {
                Dumpable annotation = field.getAnnotation(Dumpable.class);
                if (annotation == null || field.isSynthetic() ||
                        Modifier.isStatic(field.getModifiers()))
                    continue;
                /* Offset conversion applies only to primitive int fields. */
                if (annotation.oneOffset() && field.getType() != int.class)
                    throw new IllegalArgumentException("@Dumpable(oneOffset = true) requires an int field: " + field);

                String name = annotation
                        .value()
                        .isEmpty() ? field.getName() : annotation.value();
                if (fields.put(name, field) != null)
                    throw new IllegalArgumentException(
                            "Duplicate dump field " + name + " in " + type.getName());
            }
        }
        return fields;
    }

    static @Nullable Field remaining(Class<?> type)
    {
        Field result = null;
        for (Class<?> current = type; current != null; current = current.getSuperclass())
        {
            for (Field field : current.getDeclaredFields())
            {
                if (field.getAnnotation(RemainingDumpables.class) == null)
                    continue;
                if (Modifier.isStatic(field.getModifiers()) ||
                        !Map.class.isAssignableFrom(field.getType()) ||
                        field.getAnnotation(Dumpable.class) != null || result != null)
                    throw new IllegalArgumentException(
                            "Invalid @RemainingDumpables field " + field);
                if (!(field.getGenericType() instanceof ParameterizedType typeArguments) ||
                        typeArguments.getActualTypeArguments().length != 2 ||
                        typeArguments.getActualTypeArguments()[0] != String.class ||
                        typeArguments.getActualTypeArguments()[1] != String.class)
                    throw new IllegalArgumentException(
                            "@RemainingDumpables requires Map<String, String>: " + field);
                field.setAccessible(true);
                result = field;
            }
        }
        return result;
    }
}
