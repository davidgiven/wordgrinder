package com.cowlark.wordgrinder.fileio;

import com.google.common.base.Preconditions;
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
                Preconditions.checkArgument(result == null, "Duplicate enum number at " + path + ": " + number);
                result = constant;
            }
        }

        Preconditions.checkArgument(result != null, "Unknown enum number at " + path + ": " + number);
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
                Preconditions.checkArgument(!annotation.oneOffset() || field.getType() == int.class,
                        "@Dumpable(oneOffset = true) requires an int field: %s", field);

                String name = annotation
                        .value()
                        .isEmpty() ? field.getName() : annotation.value();
                Preconditions.checkArgument(!fields.containsKey(name),
                        "Duplicate dump field %s in %s", name, type.getName());
                fields.put(name, field);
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
                Preconditions.checkArgument(!(Modifier.isStatic(field.getModifiers()) ||
                        !Map.class.isAssignableFrom(field.getType()) ||
                        field.getAnnotation(Dumpable.class) != null || result != null),
                        "Invalid @RemainingDumpables field %s", field);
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
