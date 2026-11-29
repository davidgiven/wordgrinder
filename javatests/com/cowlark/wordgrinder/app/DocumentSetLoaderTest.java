package com.cowlark.wordgrinder.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertThrows;
import static org.mockito.Mockito.mock;

import com.cowlark.wordgrinder.document.DocumentStyle;
import com.cowlark.wordgrinder.document.Word;
import com.cowlark.wordgrinder.eventbus.EventBus;
import com.cowlark.wordgrinder.nativeinterface.Display;
import com.cowlark.wordgrinder.nativeinterface.Screen;
import com.cowlark.wordgrinder.utils.Injector;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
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
        var file = fixture("README-v0.8.wg");
        var styles = styles();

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

    /* Read fixtures containing full word objects, brief words and plain strings. */
    @Test
    public void loadsCompressedReadmes() throws IOException
    {
        var styles = styles();
        for (String version : List.of("0.4.1", "0.5.3", "0.6"))
        {
            var file = fixture("README-v" + version + ".wg");
            var set = DocumentSetLoader.load(file.toString(), styles);
            assertSame(version, set.documents.getFirst(), set.current);
            assertEquals(version, "Unicode test document", set.documents.get(1).name);
            var heading = set.current.paragraphs.getFirst();
            assertSame(version, styles.get("H1"), heading.style());
            var words = heading.words().stream().map(Word::getWordText).toList();
            assertEquals(version, List.of("Welcome", "to", "WordGrinder"), words.subList(0, 3));
        }
    }

    /* Restore the clipboard and convert the saved one-based cursor. */
    @Test
    public void loadsCompressedClipboard() throws IOException
    {
        var file = fixture("0.6-with-clipboard.wg");
        var set = DocumentSetLoader.load(file.toString(), styles());
        assertEquals(6, set.fileFormat);
        assertEquals(3, set.current.cursorParagraph);
        assertEquals(41, set.current.wordCount);
        assertEquals("\"Please", set.clipboard.paragraphs.getFirst().words().getFirst());
    }

    /* Report truncated compressed input as a load error. */
    @Test
    public void rejectsTruncatedCompressedInput() throws IOException
    {
        var file = fixture("README-v0.6.wg");
        byte[] data = Files.readAllBytes(file);
        Files.write(file, java.util.Arrays.copyOf(data, data.length - 8));
        assertThrows(IOException.class, () -> DocumentSetLoader.load(file.toString(), styles()));
    }

    /* Copy the bundled fixture to a file for the loader's filename API. */
    private Path fixture(String name) throws IOException
    {
        var file = files.newFile(name).toPath();
        try (var input = getClass().getResourceAsStream("/" + name))
        {
            assertNotNull("Missing fixture " + name, input);
            Files.copy(input, file, StandardCopyOption.REPLACE_EXISTING);
        }
        return file;
    }

    /* Supply the style names used by the saved paragraphs. */
    private static Map<String, DocumentStyle> styles()
    {
        var styles = new LinkedHashMap<String, DocumentStyle>();
        for (String name : List.of("H1", "H2", "H3", "L", "LB", "LN", "P", "Q", "V"))
            styles.put(name, DocumentStyle.builder(name, name).build());
        return styles;
    }

    /* Fail if loading a document attempts to use a terminal service. */
    private static <T> T unusedBackend(Class<T> type)
    {
        return mock(type, invocation -> {
            throw new AssertionError("Unexpected terminal call: " + invocation.getMethod().getName());
        });
    }
}
