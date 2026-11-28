package com.cowlark.wordgrinder.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertSame;

import com.cowlark.wordgrinder.document.DocumentStyle;
import com.cowlark.wordgrinder.document.Word;
import com.cowlark.wordgrinder.eventbus.EventBus;
import com.cowlark.wordgrinder.nativeinterface.Display;
import com.cowlark.wordgrinder.nativeinterface.Screen;
import com.cowlark.wordgrinder.utils.Injector;
import java.io.IOException;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashMap;
import java.util.List;
import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

public final class DocumentSetLoaderTest
{
    @Rule public final TemporaryFolder files = new TemporaryFolder();

    /* Supply the paragraph dependencies without starting the terminal backend. */
    @Before
    public void bindParagraphDependencies()
    {
        Injector.resetForTesting();
        Injector.bindInstance(Screen.class, unusedBackend(Screen.class));
        Injector.bindInstance(Word.class, new Word(unusedBackend(Display.class)));
        Injector.bindInstance(EventBus.class, new EventBus());
    }

    /* Clear the static injector after the test. */
    @After
    public void resetInjector()
    {
        Injector.resetForTesting();
    }

    @Test
    public void loadsVersion08Readme() throws IOException
    {
        /* Copy the bundled fixture to a file for the loader's filename API. */
        var file = files.newFile("README-v0.8.wg").toPath();
        try (var input = getClass().getResourceAsStream("/README-v0.8.wg"))
        {
            assertNotNull("Missing WordGrinder 0.8 fixture", input);
            Files.copy(input, file, StandardCopyOption.REPLACE_EXISTING);
        }

        /* Supply the style names used by the saved paragraphs. */
        var styles = new LinkedHashMap<String, DocumentStyle>();
        for (String name : List.of("H1", "H2", "H3", "L", "LB", "LN", "P", "Q", "V"))
            styles.put(name, DocumentStyle.builder(name, name).build());

        /* Check document order, selection, heading text and a saved cursor. */
        var set = DocumentSetLoader.load(file.toString(), styles);
        assertEquals(8, set.fileFormat);
        assertEquals(List.of("Welcome to WordGrinder", "Unicode test document", "User dictionary"),
                set.documents.stream().map(document -> document.name).toList());
        assertSame(set.documents.getFirst(), set.current);
        var heading = set.current.paragraphs.getFirst();
        assertSame(styles.get("H1"), heading.style());
        assertEquals(List.of("Welcome", "to", "WordGrinder"), heading.words());
        assertEquals(51, set.documents.get(1).cursorParagraph);
    }

    /* Fail if loading a document attempts to use a terminal service. */
    private static <T> T unusedBackend(Class<T> type)
    {
        return type.cast(Proxy.newProxyInstance(type.getClassLoader(), new Class<?>[]{type},
                (proxy, method, args) -> {
                    throw new AssertionError("Unexpected terminal call: " + method.getName());
                }));
    }
}
