package com.cowlark.wordgrinder.fileio;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.mockito.Mockito.mock;

import com.cowlark.wordgrinder.document.Document;
import com.cowlark.wordgrinder.document.DocumentSet;
import com.cowlark.wordgrinder.document.DocumentStyle;
import com.cowlark.wordgrinder.document.Paragraph;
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
        assertThat(set.fileFormat).isEqualTo(8);
        assertThat(set.documents.stream().map(document -> document.name).toList())
                .containsExactly("Welcome to WordGrinder", "Unicode test document", "User dictionary");
        assertThat(set.current).isSameAs(set.documents.getFirst());
        var heading = set.current.paragraphs.getFirst();
        assertThat(heading.style()).isSameAs(styles.get("H1"));
        assertThat(heading.words()).containsExactly("Welcome", "to", "WordGrinder");
        assertThat(set.documents.get(1).cursorParagraph).isEqualTo(51);
    }

    /* The oldest file has no version field, and stores the cursor inside a word. */
    @Test
    public void loadsVersion01Readme() throws IOException
    {
        var set = loadOriginalReadme("0.1");
        assertThat(set.fileFormat).isEqualTo(1);
        assertThat(set.documents).hasSize(1);
        assertThat(set.current.name).isEqualTo("README");
        assertThat(set.current.cursorParagraph).isEqualTo(18);
        assertThat(set.current.cursorOffset).isEqualTo(4);
    }

    /* Version 0.2 stores booleans and a clipboard document in the same object graph. */
    @Test
    public void loadsVersion02Readme() throws IOException
    {
        var set = loadOriginalReadme("0.2");
        assertThat(set.fileFormat).isEqualTo(2);
        assertThat(set.statusBar).isFalse();
        assertThat(set.clipboard.paragraphs.getFirst().words()).startsWith("the", "results", "can");
    }

    /* Version 0.3.3 stores multiple documents and uses cached words and styles. */
    @Test
    public void loadsVersion033Readme() throws IOException
    {
        var set = loadOriginalReadme("0.3.3");
        assertThat(set.fileFormat).isEqualTo(3);
        assertThat(set.documents).extracting(document -> document.name)
                .containsExactly("Welcome to WordGrinder", "Unicode test document");
        assertThat(set.current.cursorWord).isEqualTo(1);
        assertThat(set.current.cursorOffset).isEqualTo(2);
    }

    /* Check the selected document and the restored first paragraph in every v1 fixture. */
    private DocumentSet loadOriginalReadme(String version) throws IOException
    {
        var file = fixture("README-v" + version + ".wg");
        var styles = styles();
        var set = DocumentSetLoader.load(file.toString(), styles);
        assertThat(set.current).isSameAs(set.documents.getFirst());
        var heading = set.current.paragraphs.getFirst();
        assertThat(heading.style()).isSameAs(styles.get("H1"));
        assertThat(heading.words()).containsExactly("Welcome", "to", "WordGrinder");
        return set;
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
            assertThat(set.current).as("WordGrinder %s", version).isSameAs(set.documents.getFirst());
            assertThat(set.documents.get(1).name).as("WordGrinder %s", version).isEqualTo("Unicode test document");
            var heading = set.current.paragraphs.getFirst();
            assertThat(heading.style()).as("WordGrinder %s", version).isSameAs(styles.get("H1"));
            var words = heading.words().stream().map(Word::getWordText).toList();
            assertThat(words.subList(0, 3)).as("WordGrinder %s", version).containsExactly("Welcome", "to", "WordGrinder");
        }
    }

    /* Restore the clipboard and convert the saved one-based cursor. */
    @Test
    public void loadsCompressedClipboard() throws IOException
    {
        var file = fixture("0.6-with-clipboard.wg");
        var set = DocumentSetLoader.load(file.toString(), styles());
        assertThat(set.fileFormat).isEqualTo(6);
        assertThat(set.current.cursorParagraph).isEqualTo(3);
        assertThat(set.current.wordCount).isEqualTo(41);
        assertThat(set.clipboard.paragraphs.getFirst().words().getFirst()).isEqualTo("\"Please");
    }

    /* Report truncated compressed input as a load error. */
    @Test
    public void rejectsTruncatedCompressedInput() throws IOException
    {
        var file = fixture("README-v0.6.wg");
        byte[] data = Files.readAllBytes(file);
        Files.write(file, java.util.Arrays.copyOf(data, data.length - 8));
        assertThatExceptionOfType(IOException.class).isThrownBy(() -> DocumentSetLoader.load(file.toString(), styles()));
    }

    /* Save text metadata and styled paragraphs in a format the loader can read back. */
    @Test
    public void roundTripsSavedDocuments() throws IOException
    {
        var styles = styles();
        var set = new DocumentSet();
        var selected = new Document();
        selected.name = "Second";
        selected.viewMode = Document.ViewMode.WORD_COUNTS;
        set.documents.add(selected);
        set.current = selected;
        set.menu.accelerators.put("^O", "FO");
        set.remaining.put(".future.flag", "true");

        /* The style byte and the supplementary character both count towards the saved offset. */
        String styled = Word.createStyleByte(Word.BOLD) + "😀a";
        selected.paragraphs.set(0, Paragraph.builder().setDocumentStyle(styles.get("H1"))
                .setWords(styled, "", "tail").build());
        selected.cursorOffset = 3;
        selected.markParagraph = 0;
        selected.markWord = 0;
        selected.markOffset = 1;
        selected.renumber();

        /* Replace an existing file, then check the Lua-compatible representation and its round trip. */
        var file = files.newFile("saved.wg").toPath();
        Files.writeString(file, "old contents");
        DocumentSetSaver.save(file.toString(), set);
        assertThat(Files.readString(file))
                .startsWith("WordGrinder dumpfile v3: this is a text file; diff me!\n")
                .contains(".current: 2\n", ".documents.2.co: 6\n", ".documents.2.mo: 2\n",
                        ".documents.1.viewmode: 1\n", ".documents.2.viewmode: 4\n",
                        "#2\nH1 " + styled + "  tail\n.\n")
                .doesNotContain(".current.", ".documents.1.mo:");
        var loaded = DocumentSetLoader.load(file.toString(), styles);
        assertThat(loaded.documents).hasSize(2);
        assertThat(loaded.current).isSameAs(loaded.documents.get(1));
        assertThat(loaded.current.paragraphs.getFirst().words()).containsExactly(styled, "", "tail");
        assertThat(loaded.current.viewMode).isSameAs(Document.ViewMode.WORD_COUNTS);
        assertThat(loaded.current.cursorOffset).isEqualTo(3);
        assertThat(loaded.current.markOffset).isEqualTo(1);
        assertThat(loaded.menu.accelerators).containsEntry("^O", "FO");
        assertThat(loaded.remaining).containsEntry(".future.flag", "true");
        assertThat(selected.cursorOffset).isEqualTo(3);
    }

    /* Keep the original file when the stream encoder fails after writing metadata. */
    @Test
    public void leavesPreviousFileIntactWhenEncodingFails() throws IOException
    {
        var set = new DocumentSet();
        set.current.paragraphs.set(0, Paragraph.builder().setDocumentStyle(styles().get("P"))
                .setWords("contains a delimiter").build());
        var file = files.newFile("saved.wg").toPath();
        Files.writeString(file, "original");
        assertThatExceptionOfType(IOException.class)
                .isThrownBy(() -> DocumentSetSaver.save(file.toString(), set))
                .withMessageContaining("delimiter");
        assertThat(Files.readString(file)).isEqualTo("original");
        try (var entries = Files.list(file.getParent()))
        {
            assertThat(entries.toList()).containsExactly(file);
        }
    }

    /* Copy the bundled fixture to a file for the loader's filename API. */
    private Path fixture(String name) throws IOException
    {
        var file = files.newFile(name).toPath();
        try (var input = getClass().getResourceAsStream("/" + name))
        {
            assertThat(input).as("Missing fixture %s", name).isNotNull();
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
