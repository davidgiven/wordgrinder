package com.cowlark.wordgrinder.buildtools;

import java.io.IOException;
import java.io.Writer;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.StringJoiner;
import java.util.TreeMap;
import javax.annotation.processing.AbstractProcessor;
import javax.annotation.processing.RoundEnvironment;
import javax.annotation.processing.SupportedAnnotationTypes;
import javax.lang.model.SourceVersion;
import javax.lang.model.element.Element;
import javax.lang.model.element.ElementKind;
import javax.lang.model.element.ExecutableElement;
import javax.lang.model.element.Modifier;
import javax.lang.model.element.TypeElement;
import javax.lang.model.element.VariableElement;
import javax.lang.model.type.TypeKind;
import javax.lang.model.type.TypeMirror;
import javax.tools.Diagnostic;

/* Generates the application command class from annotated entry points. */
@SupportedAnnotationTypes("com.cowlark.wordgrinder.ui.Command")
public final class CommandProcessor extends AbstractProcessor
{
    private boolean generated;

    @Override
    public SourceVersion getSupportedSourceVersion()
    {
        return SourceVersion.latestSupported();
    }

    @Override
    public boolean process(Set<? extends TypeElement> annotations, RoundEnvironment round)
    {
        /* Emit the class only once, in the first round with command methods. */
        if (generated || annotations.isEmpty())
            return false;

        /* Use the compiler's annotation model so the processor needs no UI classes. */
        TypeElement command = annotations.iterator().next();
        Set<? extends Element> methods = round.getElementsAnnotatedWith(command);
        if (methods.isEmpty())
            return false;

        /* Group concrete action methods by their Lua command names. */
        Map<String, List<ExecutableElement>> commands = new TreeMap<>();
        for (Element element : methods)
        {
            if (!(element instanceof ExecutableElement method)
                    || method.getEnclosingElement().getKind() != ElementKind.CLASS
                    || method.getEnclosingElement().getModifiers().contains(Modifier.ABSTRACT))
                continue;

            String name = method.getEnclosingElement().getSimpleName().toString();
            if (name.endsWith("Action"))
                name = name.substring(0, name.length() - "Action".length());
            commands.computeIfAbsent(name, (String key) -> new ArrayList<>()).add(method);
        }

        /* Generate a registry that directly calls each annotated method. */
        generated = true;
        try (Writer source = processingEnv.getFiler()
                .createSourceFile("com.cowlark.wordgrinder.app.Commands",
                        methods.toArray(Element[]::new))
                .openWriter())
        {
            source.write("""
                    package com.cowlark.wordgrinder.app;

                    import com.cowlark.wordgrinder.ui.Action;
                    import org.luaj.vm2.LuaError;
                    import org.luaj.vm2.LuaTable;
                    import org.luaj.vm2.LuaValue;
                    import org.luaj.vm2.Varargs;
                    import org.luaj.vm2.lib.VarArgFunction;

                    public final class Commands
                    {
                        private Commands() {}

                        public static LuaTable luaBindings()
                        {
                            LuaTable commands = new LuaTable();
                    """);
            for (Map.Entry<String, List<ExecutableElement>> entry : commands.entrySet())
                writeLuaCommand(source, entry.getKey(), entry.getValue());
            source.write("""
                            return commands;
                        }
                    }
                    """);
        }
        catch (IOException e)
        {
            processingEnv.getMessager().printMessage(Diagnostic.Kind.ERROR,
                    "Could not generate Commands: " + e.getMessage());
        }

        /* Leave the annotation available to other processors. */
        return false;
    }

    private void writeLuaCommand(Writer source, String name, List<ExecutableElement> methods)
            throws IOException
    {
        /* Dispatch existing overloads by arity and translate action failures into Lua errors. */
        methods.sort(Comparator.comparingInt((ExecutableElement method) -> method.getParameters().size()));
        source.write("""
                            commands.set("%s", new VarArgFunction()
                            {
                                @Override
                                public Varargs invoke(Varargs args)
                                {
                                    try
                                    {
                                        switch (args.narg())
                                        {
                """.formatted(name));
        int previousArity = -1;
        for (ExecutableElement method : methods)
        {
            int arity = method.getParameters().size();
            if (arity == previousArity)
            {
                processingEnv.getMessager().printMessage(Diagnostic.Kind.ERROR,
                        "Lua command " + name + " has multiple overloads with " + arity + " arguments", method);
                continue;
            }
            previousArity = arity;
            writeLuaOverload(source, method);
        }
        source.write("""
                                            default -> throw new LuaError("Cmd.%s: unexpected number of arguments");
                                        }
                                    }
                                    catch (LuaError e)
                                    {
                                        throw e;
                                    }
                                    catch (Exception e)
                                    {
                                        throw new LuaError(e.getMessage() == null ? "Cmd.%s failed" : e.getMessage());
                                    }
                                }
                            });
                """.formatted(name, name));
    }

    private void writeLuaOverload(Writer source, ExecutableElement method) throws IOException
    {
        /* Convert each argument directly to the annotated Java parameter type. */
        List<? extends VariableElement> parameters = method.getParameters();
        StringJoiner arguments = new StringJoiner(", ");
        for (int i = 0; i < parameters.size(); i++)
            arguments.add(luaArgument(parameters.get(i), i + 1));

        /* Invoke the typed action and return any result to Lua. */
        TypeElement owner = (TypeElement) method.getEnclosingElement();
        String call = "Action.of(" + owner.getQualifiedName() + ".class)."
                + method.getSimpleName() + "(" + arguments + ")";
        TypeMirror result = method.getReturnType();
        String body = result.getKind() == TypeKind.VOID
                ? call + "; return LuaValue.NONE;"
                : "return " + luaResult(result, call) + ";";
        source.write("                            case " + parameters.size() + " -> { " + body + " }\n");
    }

    private String luaArgument(VariableElement parameter, int index)
    {
        /* Use LuaJ's checked conversions and bind Java enum constants by name. */
        TypeMirror type = parameter.asType();
        String argument = "args.arg(" + index + ")";
        String javaType = processingEnv.getTypeUtils().erasure(type).toString();
        String value = switch (type.getKind())
        {
            case BOOLEAN -> argument + ".checkboolean()";
            case BYTE, SHORT, CHAR -> "(" + type.getKind().name().toLowerCase(java.util.Locale.ROOT)
                    + ") " + argument + ".checkint()";
            case INT -> argument + ".checkint()";
            case LONG -> argument + ".checklong()";
            case FLOAT -> "(float) " + argument + ".checkdouble()";
            case DOUBLE -> argument + ".checkdouble()";
            default -> javaType.equals("java.lang.String") ? argument + ".checkjstring()"
                    : luaReferenceArgument(type, javaType, argument);
        };

        /* Preserve nullable parameters as Lua nil. */
        boolean nullable = type.getAnnotationMirrors().stream().anyMatch(annotation ->
                annotation.getAnnotationType().toString().equals("org.jspecify.annotations.Nullable"));
        return nullable ? "(" + argument + ".isnil() ? null : " + value + ")" : value;
    }

    private String luaReferenceArgument(TypeMirror type, String javaType, String argument)
    {
        /* Generate enum cases using compile-time constants and use typed userdata for other objects. */
        Element element = processingEnv.getTypeUtils().asElement(type);
        if (element == null || element.getKind() != ElementKind.ENUM)
            return "(" + javaType + ") " + argument + ".checkuserdata()";

        StringBuilder cases = new StringBuilder("switch (" + argument + ".checkjstring()) { ");
        for (Element constant : element.getEnclosedElements())
        {
            if (constant.getKind() == ElementKind.ENUM_CONSTANT)
                cases.append("case \"").append(constant.getSimpleName()).append("\" -> ")
                        .append(javaType).append('.').append(constant.getSimpleName()).append("; ");
        }
        return cases.append("default -> throw new LuaError(\"Invalid ")
                .append(element.getSimpleName()).append(" value\"); }").toString();
    }

    private String luaResult(TypeMirror type, String call)
    {
        /* Match Lua's scalar types and carry other Java values as opaque userdata. */
        if (type.getKind().isPrimitive())
            return "LuaValue.valueOf(" + call + ")";
        return processingEnv.getTypeUtils().erasure(type).toString().equals("java.lang.String")
                ? "LuaValue.valueOf(" + call + ")"
                : "LuaValue.userdataOf(" + call + ")";
    }
}
