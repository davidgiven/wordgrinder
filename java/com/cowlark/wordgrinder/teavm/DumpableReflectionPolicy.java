package com.cowlark.wordgrinder.teavm;

import org.teavm.extension.introspect.IntrospectAnnotatedElement;
import org.teavm.extension.introspect.IntrospectClass;
import org.teavm.extension.spi.reflection.SimpleReflectionPolicy;
import java.util.function.Predicate;

/**
 * Enables reflection for serialisation and constructor injection.
 */
public final class DumpableReflectionPolicy extends SimpleReflectionPolicy
{
    @Override
    protected void setup()
    {
        /* Preserve injectable constructors in the native build. */
        Predicate<IntrospectAnnotatedElement> injectable = withAnnotation(
                "com.cowlark.wordgrinder.utils.Injector$Inject");
        allClasses().reflectableMethods(method -> injectable.test(method));

        /* Keep NavigationActions' implicit constructor available to the injector. */
        selectClass("com.cowlark.wordgrinder.app.NavigationActions")
                .reflectableMethods(withParameterCount(0)
                        .and(named("<init>"))
                        .and(PUBLIC));

        /* Preserve serialised fields and constructors for nested values. */
        Predicate<IntrospectAnnotatedElement> dumpable = withAnnotation("com.cowlark.wordgrinder.fileio.Dumpable");
        Predicate<IntrospectAnnotatedElement> remaining = withAnnotation(
                "com.cowlark.wordgrinder.fileio.RemainingDumpables");
        Predicate<IntrospectAnnotatedElement> enumValue = withAnnotation("com.cowlark.wordgrinder.fileio.DumpableValue");
        allClasses().reflectableFields(dumpable
                .or(remaining)
                .or(enumValue));
        selectClasses(cls -> {
            for (IntrospectClass<?> current = cls; current != null; current = current.superclass())
            {
                if (current
                        .declaredFields()
                        .stream()
                        .anyMatch(dumpable.or(remaining)))
                    return true;
            }
            return false;
        }).reflectableMethods(withParameterCount(0).and(named("<init>")));
    }
}
