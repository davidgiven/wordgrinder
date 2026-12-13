package com.cowlark.wordgrinder.fileio;

import com.cowlark.wordgrinder.document.Document;
import com.cowlark.wordgrinder.document.DocumentSet;
import com.cowlark.wordgrinder.document.Paragraph;
import com.cowlark.wordgrinder.document.Word;
import com.cowlark.wordgrinder.document.WordRenderer;
import com.cowlark.wordgrinder.document.Position;
import com.cowlark.wordgrinder.eventbus.EventBus;
import com.cowlark.wordgrinder.nativeinterface.Display;
import com.cowlark.wordgrinder.nativeinterface.Screen;
import com.cowlark.wordgrinder.utils.Injector;
import org.junit.After;
import org.junit.Before;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.HexFormat;
import java.util.List;
import java.util.stream.Stream;
import java.util.zip.DeflaterOutputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.mockito.Mockito.mock;

public final class DocumentSetLoaderTest
{
    @Rule public final TemporaryFolder files = new TemporaryFolder();

    /* Fail if loading a document attempts to use a terminal service. */
    private static <T> T unusedBackend(Class<T> type)
    {
        return mock(type, invocation -> {
            throw new AssertionError("Unexpected terminal call: " + invocation
                    .getMethod()
                    .getName());
        });
    }

    /* Supply the paragraph dependencies without starting the terminal backend. */
    @Before
    public void bindParagraphDependencies()
    {
        Injector.resetForTesting();
        Injector.bindInstance(Screen.class, unusedBackend(Screen.class));
        Injector.bindInstance(WordRenderer.class, new WordRenderer(unusedBackend(Display.class)));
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
        Path file = fixture("README-v0.8.wg");

        /* Check document order, selection, heading text and a saved cursor. */
        DocumentSet ds = DocumentSetLoader.load(file.toString());
        assertThat(ds.getFileFormat()).isEqualTo(8);
        assertThat(ds
                .getDocuments()
                .stream()
                .map(document -> document.getName())
                .toList())
                .containsExactly("Welcome to WordGrinder", "Unicode test document", "User dictionary");
        assertThat(ds.getCurrentDocument()).isSameAs(ds
                .getDocuments()
                .getFirst());
        Paragraph heading = ds.getCurrentDocument().getParagraphs().getFirst();
        assertThat(heading.getStyle()).isEqualTo("H1");
        assertThat(heading.getWords()).containsExactly("Welcome", "to", "WordGrinder");
        assertThat(ds
                .getDocuments()
                .get(1).getCursor().paragraph()).isEqualTo(51);
    }

    /* The oldest file has no version field, and stores the cursor inside a word. */
    @Test
    public void loadsVersion01Readme() throws IOException
    {
        DocumentSet ds = loadOriginalReadme("0.1");
        assertThat(ds.getFileFormat()).isEqualTo(1);
        assertThat(ds.getDocuments()).hasSize(1);
        assertThat(ds.getCurrentDocument().getName()).isEqualTo("README");
        assertThat(ds.getCurrentDocument().getCursor().paragraph()).isEqualTo(18);
        assertThat(ds.getCurrentDocument().getCursor().offset()).isEqualTo(4);
    }

    /* Version 0.2 stores booleans and a clipboard document in the same object graph. */
    @Test
    public void loadsVersion02Readme() throws IOException
    {
        DocumentSet ds = loadOriginalReadme("0.2");
        assertThat(ds.getFileFormat()).isEqualTo(2);
        assertThat(ds.isStatusBar()).isFalse();
        assertThat(ds.getClipboard().getParagraphs()
                .getFirst()
                .getWords()).startsWith("the", "results", "can");
    }

    /* Version 0.3.3 stores multiple documents and uses cached words and styles. */
    @Test
    public void loadsVersion033Readme() throws IOException
    {
        DocumentSet ds = loadOriginalReadme("0.3.3");
        assertThat(ds.getFileFormat()).isEqualTo(3);
        assertThat(ds.getDocuments())
                .extracting(document -> document.getName())
                .containsExactly("Welcome to WordGrinder", "Unicode test document");
        assertThat(ds.getCurrentDocument().getCursor().word()).isEqualTo(1);
        assertThat(ds.getCurrentDocument().getCursor().offset()).isEqualTo(2);
    }

    /* Check the selected document and the restored first paragraph in every v1 fixture. */
    private DocumentSet loadOriginalReadme(String version) throws IOException
    {
        Path file = fixture("README-v" + version + ".wg");
        DocumentSet ds = DocumentSetLoader.load(file.toString());
        assertThat(ds.getCurrentDocument()).isSameAs(ds
                .getDocuments()
                .getFirst());
        Paragraph heading = ds.getCurrentDocument().getParagraphs().getFirst();
        assertThat(heading.getStyle()).isEqualTo("H1");
        assertThat(heading.getWords()).containsExactly("Welcome", "to", "WordGrinder");
        return ds;
    }

    /* Read fixtures containing full word objects, brief words and plain strings. */
    @Test
    public void loadsCompressedReadmes() throws IOException
    {
        for (String version : List.of("0.4.1", "0.5.3", "0.6"))
        {
            Path file = fixture("README-v" + version + ".wg");
            DocumentSet ds = DocumentSetLoader.load(file.toString());
            assertThat(ds.getCurrentDocument())
                    .as("WordGrinder %s", version)
                    .isSameAs(ds
                            .getDocuments()
                            .getFirst());
            assertThat(ds
                    .getDocuments()
                    .get(1).getName())
                    .as("WordGrinder %s", version)
                    .isEqualTo("Unicode test document");
            Paragraph heading = ds.getCurrentDocument().getParagraphs().getFirst();
            assertThat(heading.getStyle())
                    .as("WordGrinder %s", version)
                    .isEqualTo("H1");
            List<String> words = heading
                    .getWords()
                    .stream()
                    .map(Word::getWordText)
                    .toList();
            assertThat(words.subList(0, 3))
                    .as("WordGrinder %s", version)
                    .containsExactly("Welcome", "to", "WordGrinder");
        }
    }

    /* Load the remaining historical fixtures, including the CRLF streamt file. */
    @Test
    public void loadsAdditionalHistoricalReadmes() throws IOException
    {
        for (String version : List.of("0.6-v6", "0.7.2", "0.8.crlf"))
        {
            Path file = fixture("README-v" + version + ".wg");
            DocumentSet ds = DocumentSetLoader.load(file.toString());
            assertThat(ds.getDocuments())
                    .as("WordGrinder %s", version)
                    .contains(ds.getCurrentDocument());
            assertThat(ds.getCurrentDocument().getParagraphs()).isNotEmpty();
        }
    }

    /* Read the one- to six-byte unsigned integers used by historical files. */
    @Test
    public void decodesLegacyUtf8Integers() throws IOException
    {
        List<String> bytes = List.of("00", "01", "10", "c480", "e18080", "f0908080", "f4808080",
                "f980808080", "fc9080808080", "fdb080808080", "fdbfbfbfbfbf");
        List<Integer> values = List.of(0, 1, 0x10, 0x100, 0x1000, 0x10000, 0x100000,
                0x1000000, 0x10000000, 0x70000000, Integer.MAX_VALUE);

        /* Make a minimal streamz set with a single empty document and a cache reference to it. */
        ByteArrayOutputStream compressed = new ByteArrayOutputStream();
        HexFormat hex = HexFormat.of();
        try (DeflaterOutputStream tokens = new DeflaterOutputStream(compressed))
        {
            tokens.write(hex.parseHex("64000409646f63756d656e7473010165000000040763757272656e740604"));
            tokens.write(hex.parseHex("04066164646f6e730100"));
            for (int index = 0; index < bytes.size(); index++)
            {
                byte[] key = ("number" + index).getBytes(StandardCharsets.US_ASCII);
                tokens.write(4);
                tokens.write(key.length);
                tokens.write(key);
                tokens.write(5);
                tokens.write(hex.parseHex(bytes.get(index)));
            }
            tokens.write(new byte[]{0, 0});
        }

        /* The fixture omits a name, so the reader supplies and indexes one. */
        DocumentSet ds = StreamzDecoder.read(new ByteArrayInputStream(compressed.toByteArray()));
        assertThat(ds.findDocument("Document 1")).contains(ds.getCurrentDocument());

        /* Unknown add-on values survive the conversion into streamt metadata. */
        for (int index = 0; index < values.size(); index++)
            assertThat(ds.remaining).containsEntry(".addons.number" + index,
                    values
                            .get(index)
                            .toString());
    }

    /* Restore the clipboard and convert the saved one-based cursor. */
    @Test
    public void loadsCompressedClipboard() throws IOException
    {
        Path file = fixture("0.6-with-clipboard.wg");
        DocumentSet ds = DocumentSetLoader.load(file.toString());
        assertThat(ds.getFileFormat()).isEqualTo(6);
        assertThat(ds.getCurrentDocument().getCursor().paragraph()).isEqualTo(3);
        assertThat(ds.getCurrentDocument().getWordCount()).isEqualTo(41);
        assertThat(ds.getClipboard().getParagraphs()
                .getFirst()
                .getWords()
                .getFirst()).isEqualTo("\"Please");
    }

    /* Report truncated compressed input as a load error. */
    @Test
    public void rejectsTruncatedCompressedInput() throws IOException
    {
        Path file = fixture("README-v0.6.wg");
        byte[] data = Files.readAllBytes(file);
        Files.write(file, java.util.Arrays.copyOf(data, data.length - 8));
        assertThatExceptionOfType(IOException.class).isThrownBy(() -> DocumentSetLoader.load(file.toString()));
    }

    /* Save text metadata and styled paragraphs in a format the loader can read back. */
    @Test
    public void roundTripsSavedDocuments() throws IOException
    {
        DocumentSet ds = new DocumentSet();
        Document selected = ds.addDocument("Second");
        selected.setViewMode(Document.ViewMode.WORD_COUNTS);
        ds.setCurrentDocument(selected);
        ds.setFilename("named.wg");
        ds.setFindText("find me");
        ds.setReplaceText("");
        ds.getMenu().accelerators.put("^O", "FO");
        ds.setStatusBar(false);
        ds.remaining.put(".future.flag", "true");
        ds.remaining.put(".addons.htmlexport.future", "true");

        ds.getSettings().autosave.period = 5;
        ds.getSettings().htmlexport.boldOn = "<strong>";

        /* The style byte and the supplementary character both count towards the saved offset. */
        String styled = Word.createStyleByte(Word.BOLD) + "😀a";
        selected.setParagraph(0,
                Paragraph
                        .builder()
                        .setDocumentStyle("Custom")
                        .setWords(styled, "", "tail")
                        .build());
        selected.setCursor(selected.getCursor().withOffset(3));
        selected.setMark(new Position(0, 0, 1));
        selected.recountWords();

        /* Replace an existing file, then check the Lua-compatible representation and its round trip. */
        Path file = files
                .newFile("saved.wg")
                .toPath();
        Files.writeString(file, "old contents");
        DocumentSetSaver.save(file.toString(), ds);
        assertThat(Files.readString(file))
                .startsWith("WordGrinder dumpfile v3: this is a text file; diff me!\n")
                .contains(".current: 2\n", "\n.name: \"named.wg\"\n", ".documents.2.co: 6\n", ".documents.2.mo: 2\n",
                        "\n.fileformat: 8\n",
                        "\n.menu.accelerators.^O: \"FO\"\n", "\n.statusbar: false\n",
                        ".findtext: \"find me\"\n", ".replacetext: \"\"\n",
                        ".documents.1.viewmode: 1\n", ".documents.2.viewmode: 4\n",
                        ".addons.autosave.period: 5\n", ".addons.htmlexport.bold_on: \"<strong>\"\n",
                        "#2\nCustom " + styled + "  tail\n.\n")
                .doesNotContain(".current.", ".currentDocument", "\n.filename:", ".documents.1.mo:");
        DocumentSet loaded = DocumentSetLoader.load(file.toString());
        assertThat(loaded.getFindText()).isEqualTo("find me");
        assertThat(loaded.getReplaceText()).isEmpty();
        assertThat(loaded.getDocuments()).hasSize(2);
        assertThat(loaded.getCurrentDocument()).isSameAs(loaded
                .getDocuments()
                .get(1));
        assertThat(loaded.findDocument("Second")).contains(loaded.getCurrentDocument());
        assertThat(loaded.getCurrentDocument().getParagraphs()
                .getFirst()
                .getStyle()).isEqualTo("Custom");
        assertThat(loaded.getCurrentDocument().getParagraphs()
                .getFirst()
                .getWords()).containsExactly(styled, "", "tail");
        assertThat(loaded.getCurrentDocument().getViewMode()).isSameAs(Document.ViewMode.WORD_COUNTS);
        assertThat(loaded.getCurrentDocument().getCursor().offset()).isEqualTo(3);
        assertThat(loaded.getCurrentDocument().getMark().offset()).isEqualTo(1);
        assertThat(loaded.getMenu().accelerators).containsEntry("^O", "FO");
        assertThat(loaded.isStatusBar()).isFalse();
        assertThat(loaded.remaining).containsEntry(".future.flag", "true");
        assertThat(loaded.remaining).containsEntry(".addons.htmlexport.future", "true");
        assertThat(loaded.getSettings().autosave.period).isEqualTo(5);
        assertThat(loaded.getSettings().htmlexport.boldOn).isEqualTo("<strong>");
        assertThat(selected.getCursor().offset()).isEqualTo(3);
    }

    /* Keep the original file when the stream encoder fails after writing metadata. */
    @Test
    public void leavesPreviousFileIntactWhenEncodingFails() throws IOException
    {
        DocumentSet ds = new DocumentSet();
        ds.getCurrentDocument().setParagraph(0,
                Paragraph
                        .builder()
                        .setDocumentStyle("P")
                        .setWords("contains a delimiter")
                        .build());
        Path file = files
                .newFile("saved.wg")
                .toPath();
        Files.writeString(file, "original");
        assertThatExceptionOfType(IOException.class)
                .isThrownBy(() -> DocumentSetSaver.save(file.toString(), ds))
                .withMessageContaining("delimiter");
        assertThat(Files.readString(file)).isEqualTo("original");
        try (Stream<Path> entries = Files.list(file.getParent()))
        {
            assertThat(entries.toList()).containsExactly(file);
        }
    }

    /* Copy the bundled fixture to a file for the loader's filename API. */
    private Path fixture(String name) throws IOException
    {
        Path file = files
                .newFile(name)
                .toPath();
        try (InputStream input = getClass().getResourceAsStream("/" + name))
        {
            assertThat(input)
                    .as("Missing fixture %s", name)
                    .isNotNull();
            Files.copy(input, file, StandardCopyOption.REPLACE_EXISTING);
        }
        return file;
    }
}
