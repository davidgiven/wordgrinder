package com.cowlark.wordgrinder.buildtools;

import java.io.IOException;
import java.io.Writer;
import java.util.Set;
import javax.annotation.processing.AbstractProcessor;
import javax.annotation.processing.RoundEnvironment;
import javax.annotation.processing.SupportedAnnotationTypes;
import javax.lang.model.SourceVersion;
import javax.lang.model.element.Element;
import javax.lang.model.element.TypeElement;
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

        /* Create the empty class for javac to compile in a subsequent round. */
        generated = true;
        try (Writer source = processingEnv.getFiler()
                .createSourceFile("com.cowlark.wordgrinder.app.Commands",
                        methods.toArray(Element[]::new))
                .openWriter())
        {
            source.write("""
                    package com.cowlark.wordgrinder.app;

                    public final class Commands
                    {
                        private Commands() {}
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
}
