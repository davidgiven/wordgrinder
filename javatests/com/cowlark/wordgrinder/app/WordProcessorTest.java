package com.cowlark.wordgrinder.app;

import com.cowlark.wordgrinder.BuildInfo;
import com.cowlark.wordgrinder.app.LookAndFeelAddon.ConfigureLookAndFeelAction;
import com.cowlark.wordgrinder.document.Document;
import com.cowlark.wordgrinder.document.Document.ViewMode;
import com.cowlark.wordgrinder.document.DocumentSet;
import com.cowlark.wordgrinder.document.DocumentStyle;
import com.cowlark.wordgrinder.document.Paragraph;
import com.cowlark.wordgrinder.document.Word;
import com.cowlark.wordgrinder.document.Position;
import com.cowlark.wordgrinder.eventbus.BuildStatusBarEvent;
import com.cowlark.wordgrinder.eventbus.ChangedEvent;
import com.cowlark.wordgrinder.eventbus.DocumentLoadedEvent;
import com.cowlark.wordgrinder.eventbus.DrawWordEvent;
import com.cowlark.wordgrinder.eventbus.IdleEvent;
import com.cowlark.wordgrinder.eventbus.KeyTypedEvent;
import com.cowlark.wordgrinder.eventbus.RedrawEvent;
import com.cowlark.wordgrinder.eventbus.RegisterAddonsEvent;
import com.cowlark.wordgrinder.eventbus.WaitingForUserEvent;
import com.cowlark.wordgrinder.exporter.MarkdownExporter;
import com.cowlark.wordgrinder.fileio.DocumentClipboard;
import com.cowlark.wordgrinder.fileio.DocumentSetSaver;
import com.cowlark.wordgrinder.importer.MarkdownImporter;
import com.cowlark.wordgrinder.nativeinterface.Clipboard;
import com.cowlark.wordgrinder.nativeinterface.Screen.MouseInputEvent;
import com.cowlark.wordgrinder.nativeinterface.System;
import com.cowlark.wordgrinder.settings.AutosaveDocumentSetSettings;
import com.cowlark.wordgrinder.settings.DebugGlobalSettings;
import com.cowlark.wordgrinder.settings.DictionarySource;
import com.cowlark.wordgrinder.settings.DirectoriesGlobalSettings;
import com.cowlark.wordgrinder.settings.GlobalSettings;
import com.cowlark.wordgrinder.settings.GuiGlobalSettings;
import com.cowlark.wordgrinder.settings.HtmlExportDocumentSetSettings;
import com.cowlark.wordgrinder.settings.LookAndFeelGlobalSettings;
import com.cowlark.wordgrinder.ui.Action;
import com.cowlark.wordgrinder.ui.FailedActionException;
import com.cowlark.wordgrinder.ui.FileBrowser;
import com.cowlark.wordgrinder.utils.Injector;
import org.junit.Test;
import org.mockito.InOrder;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.zip.GZIPOutputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.junit.Assume.assumeTrue;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;

public class WordProcessorTest extends WordProcessorTestSupport
{
    /* Check exactly what the drawing listener marks without depending on terminal output. */
    private static int spellingStyle(Fixture fixture, String word, boolean firstWord)
    {
        DrawWordEvent event = new DrawWordEvent(word, 0, 0, firstWord);
        fixture.bus.fireEvent(event);
        return event.currentStyle;
    }

    /* Open a startup document through the normal loader and update recents. */
    @Test
    public void loadsStartupDocument() throws IOException
    {
        Fixture fixture = new Fixture();
        Path file = files
                .newFile("startup.wg")
                .toPath();
        DocumentSet ds = new DocumentSet();
        ds.getCurrentDocument().setParagraph(0, fixture.paragraph("startup", "content"));
        DocumentSetSaver.save(file.toString(), ds);

        /* Start the editor and stop at its first request for input. */
        assertThatExceptionOfType(Stop.class)
                .isThrownBy(() -> fixture.processor.run(file.toString(), false));
        assertThat(fixture.processor
                .getDocumentSet()
                .getFilename()).isEqualTo(file.toString());
        assertThat(fixture.processor.getCurrentDocument().getParagraphs()
                .getFirst()
                .getWords())
                .containsExactly("startup", "content");
        assertThat(fixture.settings.recents).containsExactly(file.toString());
    }

    /* A missing positional path supplies a save name without creating a file. */
    @Test
    public void opensBlankDocumentAtNewStartupPath()
    {
        Fixture fixture = new Fixture();
        Path file = files
                .getRoot()
                .toPath()
                .resolve("new.wg");

        assertThatExceptionOfType(Stop.class)
                .isThrownBy(() -> fixture.processor.run(file.toString(), true));
        assertThat(fixture.processor
                .getDocumentSet()
                .getFilename()).isEqualTo(file.toString());
        assertThat(fixture.processor.getDocumentSet().isChanged()).isFalse();
        assertThat(file).doesNotExist();
    }

    /* Load a system word list, highlight misspellings, and add one to the user dictionary. */
    @Test
    public void spellchecksAndAddsWordsFromTheMenu() throws IOException
    {
        Fixture fixture = new Fixture();
        DocumentSet ds = fixture.processor.getDocumentSet();
        Path dictionary = files
                .newFile("words")
                .toPath();
        Files.writeString(dictionary, "hello\n");
        String styledMisspelling = Word.createStyleByte(Word.BOLD) + "(wrng!)";
        ds.getCurrentDocument().setParagraph(0, fixture.paragraph("Hello", styledMisspelling, "123"));
        fixture.keys("KEY_ESCAPE", "f", "g", "d");
        if (BuildInfo.WINDOWS)
            fixture.keys("KEY_DOWN", "KEY_DOWN", "KEY_RETURN");
        fixture.keys(dictionary.toString(), "KEY_RETURN",
                "KEY_ESCAPE", "f", "t", "k", " ", "KEY_RETURN",
                "KEY_ESCAPE", "e", "k", "f");
        fixture.run();

        /* FindNextMisspeltWord accepts sentence-initial capitals and selects the styled word in full. */
        assertThat(ds.getSettings().spellchecker.enabled).isTrue();
        assertThat(ds.getCurrentDocument().getMark().word()).isEqualTo(1);
        assertThat(ds.getCurrentDocument().getCursor().offset()).isEqualTo(styledMisspelling.length());
        DrawWordEvent rendered = new DrawWordEvent(styledMisspelling, 0, Word.ITALIC, false);
        fixture.bus.fireEvent(rendered);
        assertThat(rendered.currentStyle).isEqualTo(Word.ITALIC | Word.DIM);
        GlobalSettings saved = GlobalSettings.loadGlobalSettings(files
                .getRoot()
                .toPath()
                .resolve("config")
                .toString());
        assertThat(saved.systemdictionary.filename).isEqualTo(dictionary.toString());

        /* Adding the word strips the controls and punctuation and updates highlighting immediately. */
        fixture.keys("KEY_ESCAPE", "e", "k", "a", "KEY_ESCAPE", "e", "k", "f");
        fixture.run();
        Document user = ds
                .findDocument("User dictionary")
                .orElseThrow();
        assertThat(user.getParagraphs()
                .getLast()
                .getStyle()).isEqualTo("V");
        assertThat(user.getParagraphs()
                .getLast()
                .getWords()).containsExactly("wrng");
        rendered = new DrawWordEvent(styledMisspelling, 0, Word.ITALIC, false);
        fixture.bus.fireEvent(rendered);
        assertThat(rendered.currentStyle).isEqualTo(Word.ITALIC);
        assertThat(fixture.messageWrites()).contains("No misspelt words found.");
    }

    /* Match stored capitalisation, with a sentence-initial exception for lowercase entries. */
    @Test
    public void spellchecksCaseAndNormalisesQuotes() throws IOException
    {
        Fixture fixture = new Fixture();
        Path dictionary = files
                .newFile("case-sensitive-words")
                .toPath();
        Files.writeString(dictionary, "lower\nUPPER\nthere's\n");
        fixture.settings.systemdictionary.filename = dictionary.toString();
        fixture.settings.systemdictionary.source = DictionarySource.EXTERNAL;
        DocumentSet ds = fixture.processor.getDocumentSet();
        ds.getSettings().spellchecker.enabled = true;
        ds.getSettings().spellchecker.useuserdictionary = false;

        assertThat(spellingStyle(fixture, "lower", false)).isZero();
        assertThat(spellingStyle(fixture, "Lower", true)).isZero();
        assertThat(spellingStyle(fixture, "Lower", false)).isEqualTo(Word.DIM);
        assertThat(spellingStyle(fixture, "LOWER", true)).isEqualTo(Word.DIM);
        assertThat(spellingStyle(fixture, "upper", false)).isEqualTo(Word.DIM);
        assertThat(spellingStyle(fixture, "Upper", true)).isEqualTo(Word.DIM);
        assertThat(spellingStyle(fixture, "UPPER", false)).isZero();
        assertThat(spellingStyle(fixture, "there’s", false)).isZero();
        assertThat(spellingStyle(fixture, "There’s", false)).isEqualTo(Word.DIM);
        assertThat(spellingStyle(fixture, "There’s", true)).isZero();
    }

    /* Load an external gzip word list through the same chooser as a plain file. */
    @Test
    public void loadsCompressedExternalDictionary() throws IOException
    {
        Fixture fixture = new Fixture();
        DocumentSet ds = fixture.processor.getDocumentSet();
        ds.getSettings().spellchecker.enabled = true;
        Path dictionary = files
                .newFile("words.gz")
                .toPath();
        try (GZIPOutputStream output = new GZIPOutputStream(Files.newOutputStream(dictionary)))
        {
            output.write("hello\n".getBytes(StandardCharsets.UTF_8));
        }

        /* Check that the selected file supplies the spellchecker's words. */
        fixture.keys("KEY_ESCAPE", "f", "g", "d");
        if (BuildInfo.WINDOWS)
            fixture.keys("KEY_DOWN", "KEY_DOWN", "KEY_RETURN");
        fixture.keys(dictionary.toString(), "KEY_RETURN");
        fixture.run();
        assertThat(fixture.settings.systemdictionary.filename).isEqualTo(dictionary.toString());
        DrawWordEvent recognised = new DrawWordEvent("hello", 0, Word.ITALIC, false);
        DrawWordEvent misspelt = new DrawWordEvent("wrng", 0, Word.ITALIC, false);
        fixture.bus.fireEvent(recognised);
        fixture.bus.fireEvent(misspelt);
        assertThat(recognised.currentStyle).isEqualTo(Word.ITALIC);
        assertThat(misspelt.currentStyle).isEqualTo(Word.ITALIC | Word.DIM);
    }

    /* Switch bundled dictionaries and check both spelling and saved preferences. */
    @Test
    public void choosesEitherBundledDictionaryOnWindows() throws IOException
    {
        assumeTrue(BuildInfo.WINDOWS);
        Fixture fixture = new Fixture();
        DocumentSet ds = fixture.processor.getDocumentSet();
        ds.getSettings().spellchecker.enabled = true;
        String configDirectory = files
                .getRoot()
                .toPath()
                .resolve("config")
                .toString();

        /* The American-Canadian dictionary accepts “color”. */
        fixture.keys("KEY_ESCAPE", "f", "g", "d", "KEY_DOWN", "KEY_RETURN");
        fixture.run();
        GlobalSettings saved = GlobalSettings.loadGlobalSettings(configDirectory);
        assertThat(saved.systemdictionary.source).isEqualTo(DictionarySource.AMERICAN_CANADIAN);
        assertThat(saved.systemdictionary.filename).isNull();
        DrawWordEvent rendered = new DrawWordEvent("color", 0, Word.ITALIC, false);
        fixture.bus.fireEvent(rendered);
        assertThat(rendered.currentStyle).isEqualTo(Word.ITALIC);

        /* Reopening the chooser starts at the current dictionary. */
        fixture.keys("KEY_ESCAPE", "f", "g", "d", "KEY_UP", "KEY_RETURN");
        fixture.run();
        saved = GlobalSettings.loadGlobalSettings(configDirectory);
        assertThat(saved.systemdictionary.source).isEqualTo(DictionarySource.BRITISH);
        assertThat(saved.systemdictionary.filename).isNull();
        rendered = new DrawWordEvent("color", 0, Word.ITALIC, false);
        fixture.bus.fireEvent(rendered);
        assertThat(rendered.currentStyle).isEqualTo(Word.ITALIC | Word.DIM);
    }

    /* Configure autosave in the menu and write a recovery copy after the idle interval. */
    @Test
    public void writesAnAutosaveWithoutChangingTheActiveFile() throws IOException
    {
        Fixture fixture = new Fixture();
        DocumentSet ds = fixture.processor.getDocumentSet();
        Path original = files
                .newFile("draft%t.wg")
                .toPath();
        Path recoveryDirectory = files
                .newFolder("recovery")
                .toPath();
        fixture.settings.directories.autosaves = recoveryDirectory.toString();
        Files.writeString(original, "previous contents");
        ds.setFilename(original.toString());
        ds.getCurrentDocument().setParagraph(0, fixture.paragraph("unsaved", "text"));
        fixture.keys("KEY_ESCAPE", "f", "t", "a", " ", "KEY_DOWN", "KEY_^U", "1",
                "KEY_DOWN", "KEY_^U", "%F.%%.recovery.wg", "KEY_RETURN");
        fixture.run();

        /* The first idle event starts the timer, and an elapsed interval writes the copy. */
        AutosaveDocumentSetSettings settings = ds.getSettings().autosave;
        assertThat(settings.enabled).isTrue();
        assertThat(settings.period).isEqualTo(1);
        assertThat(settings.lastsaved).isNull();
        Path recovery = recoveryDirectory.resolve("draft%t.%.recovery.wg");
        fixture.bus.fireEvent(new IdleEvent());
        assertThat(recovery).doesNotExist();
        settings.lastsaved = 1L;
        fixture.bus.fireEvent(new IdleEvent());

        assertThat(Files.readString(recovery)).contains("P unsaved text");
        assertThat(Files.readString(original)).isEqualTo("previous contents");
        assertThat(ds.getFilename()).isEqualTo(original.toString());
        assertThat(ds.isChanged()).isTrue();
        assertThat(ds.isJustChanged()).isTrue();
    }

    /* Configure a scrapbook and append styled selections and clipboard contents through the menu. */
    @Test
    public void collectsStyledFragmentsInTheScrapbook()
    {
        Fixture fixture = new Fixture();
        DocumentSet ds = fixture.processor.getDocumentSet();
        Document source = ds.getCurrentDocument();
        String bold = Word.createStyleByte(Word.BOLD);
        source.setParagraph(0, fixture.paragraph(bold + "extract"));
        source.setMark(new Position(0, 0, 0));
        source.setCursor(source.getCursor().withOffset(8));
        fixture.keys("KEY_ESCAPE", "f", "t", "s", "KEY_^U", "Clippings", "KEY_RETURN",
                "KEY_ESCAPE", "e", "s", "c",
                "KEY_ESCAPE", "e", "s", "p");
        fixture.run();

        Document scrapbook = ds
                .findDocument("Clippings")
                .orElseThrow();
        assertThat(ds.getCurrentDocument()).isSameAs(source);
        assertThat(source.getParagraphs()
                .getFirst()
                .getWords()).containsExactly(bold + "extract");
        assertThat(scrapbook.getParagraphs())
                .extracting(Paragraph::getStyle)
                .containsExactly("P", "H1", "P", "H1", "P");
        assertThat(scrapbook.getParagraphs()
                .get(1)
                .getWords()
                .getLast()).matches("[0-9]{4}-[0-9]{2}-[0-9]{2}\\.[0-9]{4}:");
        assertThat(scrapbook.getParagraphs()
                .getLast()
                .getWords()).containsExactly(bold + "extract");

        /* Cutting appends another entry and removes the original selection. */
        source.setMark(new Position(0, 0, 0));
        fixture.keys("KEY_ESCAPE", "e", "s", "t");
        fixture.run();
        assertThat(ds.getCurrentDocument()).isSameAs(source);
        assertThat(source.getParagraphs()
                .getFirst()
                .getWords()).containsExactly("");
        assertThat(scrapbook.getParagraphs()).hasSize(7);
        assertThat(scrapbook.getParagraphs()
                .getLast()
                .getWords()).containsExactly(bold + "extract");
    }

    /* Enable smart quotes from the menu and use opening and closing quotes while typing. */
    @Test
    public void configuresAndTypesSmartQuotes()
    {
        Fixture fixture = new Fixture();
        DocumentSet ds = fixture.processor.getDocumentSet();
        fixture.keys("KEY_ESCAPE", "f", "t", "q", " ", "KEY_RETURN", "'", "hello", "'");
        fixture.run();

        assertThat(ds.getSettings().smartquotes.singlequotes).isTrue();
        assertThat(ds.isChanged()).isTrue();
        assertThat(ds.getCurrentDocument().getParagraphs()
                .getFirst()
                .getWords()).containsExactly("‘hello’");
    }

    /* Fake typing on the keyboard. */
    @Test
    public void typesNestedAndCustomSmartQuotes()
    {
        Fixture fixture = new Fixture();
        DocumentSet ds = fixture.processor.getDocumentSet();
        ds.getSettings().smartquotes.singlequotes = true;
        ds.getSettings().smartquotes.doublequotes = true;
        ds.getSettings().smartquotes.rightsingle = "%";
        fixture.keys("b", "l", "o", "r", "b", "'", "s");
        fixture.run();
        assertThat(ds.getCurrentDocument().getParagraphs()
                .getFirst()
                .getWords()).containsExactly("blorb%s");

        ds.getSettings().smartquotes.rightsingle = "’";
        fixture.keys("KEY_RETURN", "\"", "'", "n", "e", "s", "t", "e", "d", "'", "\"");
        fixture.run();
        assertThat(ds.getCurrentDocument().getParagraphs()
                .getLast()
                .getWords()).containsExactly("“‘nested’”");
    }

    /* Convert the selection in place, preserving styles and skipping raw paragraphs. */
    @Test
    public void convertsSelectedQuotesAndSupportsUndo()
    {
        Fixture fixture = new Fixture();
        Document document = fixture.processor.getCurrentDocument();
        String bold = Word.createStyleByte(Word.BOLD);
        document.setParagraph(0, fixture.paragraph(bold + "'styled'"));
        document.addParagraph(fixture
                .paragraph("'raw'")
                .withStyle("RAW"));
        document.setMark(new Position(0, 0, 0));
        document.setCursor(new Position(1, document.getCursor().word(), 5));
        fixture.keys("KEY_ESCAPE", "e", "q");
        fixture.run();

        assertThat(document.getParagraphs()
                .getFirst()
                .getWords()).containsExactly(bold + "‘styled’");
        assertThat(document.getParagraphs()
                .getLast()
                .getWords()).containsExactly("'raw'");
        assertThat(document.getMark()).isNull();

        /* Convert back through the other menu entry, then undo that edit. */
        document.setMark(new Position(0, 0, 0));
        fixture.keys("KEY_ESCAPE", "e", "w");
        fixture.run();
        assertThat(document.getParagraphs()
                .getFirst()
                .getWords()).containsExactly(bold + "'styled'");

        fixture.keys("KEY_^Z");
        fixture.run();
        assertThat(document.getParagraphs()
                .getFirst()
                .getWords()).containsExactly(bold + "‘styled’");
        assertThat(document.getParagraphs()
                .getLast()
                .getWords()).containsExactly("'raw'");
    }

    /* Search literally across paragraphs, replace the selection and find the next occurrence. */
    @Test
    public void findsAndReplacesStyledPhrasesFromTheMenu()
    {
        Fixture fixture = new Fixture();
        Document document = fixture.processor.getCurrentDocument();
        String bold = Word.createStyleByte(Word.BOLD);
        document.setParagraph(0, fixture.paragraph("A" + bold + "."));
        document.addParagraph(fixture.paragraph("b’😀", "a.", "B‘😀"));
        fixture.keys("KEY_ESCAPE", "e", "f", "A. b'😀", "KEY_DOWN", "new  words", "KEY_RETURN");
        fixture.run();

        /* Match styled punctuation literally and report the original UTF-16 offsets. */
        assertThat(document.getMark().paragraph()).isZero();
        assertThat(document.getMark().offset()).isZero();
        assertThat(document.getCursor().paragraph()).isEqualTo(1);
        assertThat(document.getCursor().offset()).isEqualTo(4);

        /* Replace across the paragraph boundary and select the next match. */
        fixture.keys("KEY_^R");
        fixture.run();
        assertThat(document.getParagraphs()).hasSize(1);
        assertThat(document.getParagraphs()
                .getFirst()
                .getWords())
                .extracting(Word::getWordText)
                .containsExactly("new", "", "words", "a.", "B‘😀");
        assertThat(document.getMark().word()).isEqualTo(3);
        assertThat(document.getCursor().word()).isEqualTo(4);

        /* Search wraps past the end of the document and reselects the remaining phrase. */
        fixture.keys("KEY_^K");
        fixture.run();
        assertThat(document.getMark().word()).isEqualTo(3);
        assertThat(document.getCursor().offset()).isEqualTo(4);
    }

    /* Reopen a named document through the recent-files menu and persist its new position. */
    @Test
    public void reopensAndRecordsRecentDocuments() throws IOException
    {
        Fixture fixture = new Fixture();
        Path directory = files
                .getRoot()
                .toPath();
        Path first = directory.resolve("first.wg");
        Path second = directory.resolve("second.wg");
        DocumentSetSaver.save(first.toString(), new DocumentSet());
        DocumentSetSaver.save(second.toString(), new DocumentSet());
        fixture.settings.recents.addAll(List.of(first.toString(), second.toString(), first.toString()));
        for (int index = 0; index < 9; index++)
            fixture.settings.recents.add(directory
                    .resolve("old" + index + ".wg")
                    .toString());

        /* Open the second entry, then select the previous first entry at its new position. */
        fixture.keys("KEY_ESCAPE", "f", "r", "2", "KEY_ESCAPE", "f", "r", "2");
        fixture.run();

        assertThat(fixture.processor
                .getDocumentSet()
                .getFilename()).isEqualTo(first.toString());
        assertThat(fixture.settings.recents)
                .hasSize(9)
                .doesNotHaveDuplicates()
                .startsWith(first.toString(), second.toString());
        GlobalSettings saved = GlobalSettings.loadGlobalSettings(directory
                .resolve("config")
                .toString());
        assertThat(saved.recents).containsExactlyElementsOf(fixture.settings.recents);
    }

    /* Restore the selected document, styled words and Lua's UTF-8 cursor and mark offsets. */
    @Test
    public void loadsAStreamtDocumentSetFromTheMenu() throws IOException
    {
        Fixture fixture = new Fixture();
        Path file = files
                .newFile("documents.wg")
                .toPath();
        Files.writeString(file, """
                WordGrinder dumpfile v3: this is a text file; diff me!
                .fileformat: 8
                .current: 2
                .documents.1.name: "First"
                .documents.2.name: "Second"
                .documents.2.co: 6
                .documents.2.mp: 1
                .documents.2.mw: 1
                .documents.2.mo: 2
                .menu.accelerators.F1: "^O"
                .menu.accelerators.^O: "F1"
                #1
                H1 First  heading
                .
                #2
                P a😀b
                .
                """.replace("\n", "\r\n"));

        fixture.keys("KEY_ESCAPE", "f", "o", file.toString(), "KEY_RETURN");
        fixture.run();
        assertThat(fixture.dialogues).isEmpty();
        DocumentSet ds = fixture.processor.getDocumentSet();
        assertThat(ds.getFilename()).isEqualTo(file.toString());
        assertThat(ds.getCurrentDocument()).isSameAs(ds
                .getDocuments()
                .get(1));
        assertThat(ds.findDocument("Second")).contains(ds.getCurrentDocument());
        assertThat(ds
                .getDocuments()
                .getFirst().getParagraphs()
                .getFirst()
                .getWords()).containsExactly("First", "", "heading");
        assertThat(ds
                .getDocuments()
                .getFirst().getParagraphs()
                .getFirst()
                .getStyle()).isEqualTo("H1");
        assertThat(ds.getCurrentDocument().getCursor().offset()).isEqualTo(3);
        assertThat(ds.getCurrentDocument().getMark().offset()).isEqualTo(1);
        assertThat(ds.getMenu().accelerators).isEqualTo(Map.of("F1", "^O", "^O", "F1"));
        assertThat(ds.isChanged()).isFalse();
    }

    /* Import via the File menu and preserve the active set when a name collides. */
    @Test
    public void importsIntoTheCurrentSetFromTheMenu() throws IOException, FailedActionException
    {
        Fixture fixture = new Fixture();
        DocumentSet ds = fixture.processor.getDocumentSet();
        Path file = files
                .newFile("notes.md")
                .toPath();
        Files.writeString(file, "# Imported heading\n");
        fixture.keys("KEY_ESCAPE", "f", "i", "m", file.toString(), "KEY_RETURN");
        fixture.run();
        assertThat(fixture.dialogues).isEmpty();
        assertThat(fixture.processor.getDocumentSet()).isSameAs(ds);
        assertThat(ds.getCurrentDocument().getName()).isEqualTo("notes.md");
        assertThat(ds.getCurrentDocument().getParagraphs()
                .getLast()
                .getStyle()).isEqualTo("H1");
        assertThat(ds.isChanged()).isTrue();

        /* A second import keeps the first document and assigns a unique name. */
        Document first = ds.getCurrentDocument();
        ImportExportActions.ImportFileAction importer = Action.of(ImportExportActions.ImportFileAction.class);
        importer.execute(ImportExportActions.Format.MARKDOWN,
                file.toString());
        assertThat(ds.getDocuments()).hasSize(3);
        assertThat(ds.findDocument("notes.md")).contains(first);
        assertThat(ds.findDocument("notes.md-1")).contains(ds.getCurrentDocument());
    }

    /* Export the active document through the File menu using its HTML settings. */
    @Test
    public void exportsHtmlFromTheMenu() throws IOException
    {
        Fixture fixture = new Fixture();
        DocumentSet ds = fixture.processor.getDocumentSet();
        ds.renameDocument(ds.getCurrentDocument(), "notes.wg");
        ds.getCurrentDocument().setParagraph(0, fixture.paragraph(Word.createStyleByte(Word.BOLD) + "é<&"));
        ds.getSettings().htmlexport.boldOn = "<strong>";
        ds.getSettings().htmlexport.boldOff = "</strong>";
        Path chosen = files
                .getRoot()
                .toPath()
                .resolve("output");
        fixture.keys("KEY_ESCAPE", "f", "e", "h", chosen.toString(), "KEY_RETURN");
        fixture.run();
        assertThat(fixture.dialogues).isEmpty();
        assertThat(Files.readString(chosen.resolveSibling("output.html")))
                .contains("<title>notes.wg</title>", "<p><strong>é&lt;&amp;</strong></p>");
        assertThat(ds.getCurrentDocument().getName()).isEqualTo("notes.wg");
        assertThat(ds.isChanged()).isFalse();
    }

    /* Configure page count through the menu and render it from the active document. */
    @Test
    public void configuresPageCountFromTheMenu()
    {
        Fixture fixture = new Fixture();
        DocumentSet ds = fixture.processor.getDocumentSet();
        ds.getCurrentDocument().setParagraph(0, fixture.paragraph("one", "two", "three", "four", "five"));

        /* Reject zero, then confirm a page size of two words. */
        fixture.keys("KEY_ESCAPE", "f", "t", "p", " ", "KEY_DOWN",
                "KEY_^U", "0", "KEY_RETURN", " ", "KEY_^U", "2", "KEY_RETURN");
        fixture.run();

        assertThat(ds.getSettings().pagecount.enabled).isTrue();
        assertThat(ds.getSettings().pagecount.wordsperpage).isEqualTo(2);
        assertThat(ds.isChanged()).isTrue();
        assertThat(fixture.writes).anyMatch(write -> write
                .text()
                .contains("Parameter error"));
        assertThat(fixture.writes).anyMatch(write -> write
                .text()
                .contains("2 pages"));
    }

    /* Configure HTML tags through the menu and use them on the next export. */
    @Test
    public void configuresHtmlExportFromTheMenu() throws IOException
    {
        Fixture fixture = new Fixture();
        DocumentSet ds = fixture.processor.getDocumentSet();
        ds.getCurrentDocument().setParagraph(0, fixture.paragraph(Word.createStyleByte(Word.UNDERLINE) + "hello"));
        HtmlExportDocumentSetSettings settings = ds.getSettings().htmlexport;
        settings.boldOn = "<strong>";

        /* Cancel an edit, then reopen the dialogue and confirm new underline tags. */
        fixture.keys("KEY_ESCAPE", "f", "t", "h", "KEY_^U", "<discard>", "KEY_ESCAPE");
        fixture.run();
        assertThat(settings.underlineOn).isEqualTo("<u>");
        assertThat(ds.isChanged()).isFalse();

        /* Export using the newly saved settings. */
        Path output = files
                .getRoot()
                .toPath()
                .resolve("configured.html");
        fixture.keys("KEY_ESCAPE", "f", "t", "h", "KEY_^U", "<ins>",
                "KEY_DOWN", "KEY_^U", "</ins>", "KEY_RETURN",
                "KEY_ESCAPE", "f", "e", "h", output.toString(), "KEY_RETURN");
        fixture.run();
        assertThat(fixture.dialogues).isEmpty();
        assertThat(settings.underlineOn).isEqualTo("<ins>");
        assertThat(settings.underlineOff).isEqualTo("</ins>");
        assertThat(settings.boldOn).isEqualTo("<strong>");
        assertThat(ds.isChanged()).isTrue();
        assertThat(Files.readString(output)).contains("<p><ins>hello</ins></p>");
    }

    /* Export ODT as a binary package that the import action can read back. */
    @Test
    public void exportsAndImportsAnOpenDocumentPackage() throws IOException, FailedActionException
    {
        Fixture fixture = new Fixture();
        DocumentSet ds = fixture.processor.getDocumentSet();
        ds.getCurrentDocument().setParagraph(0, fixture.paragraph("hello", "😀"));
        Path file = files
                .newFile("notes.odt")
                .toPath();
        ImportExportActions.ExportFileAction exporter = Action.of(ImportExportActions.ExportFileAction.class);
        exporter.execute(ImportExportActions.Format.ODT, file.toString());

        /* Import the exported file through the same application action as the menu. */
        ImportExportActions.ImportFileAction importer = Action.of(ImportExportActions.ImportFileAction.class);
        importer.execute(ImportExportActions.Format.ODT, file.toString());
        assertThat(ds.getCurrentDocument().getParagraphs()
                .getFirst()
                .getWords()).containsExactly("hello", "😀");
        assertThat(ds.getCurrentDocument().getName()).isEqualTo("notes.odt");
    }

    /* Save an unnamed set through the menu, then reuse the chosen file on the next save. */
    @Test
    public void savesToTheChosenFileAndReusesIt() throws IOException, FailedActionException
    {
        Fixture fixture = new Fixture();
        DocumentSet ds = fixture.processor.getDocumentSet();
        Path requested = files
                .getRoot()
                .toPath()
                .resolve("notes");
        Path destination = requested.resolveSibling("notes.wg");
        ds.setChanged(true);
        ds.setJustChanged(true);
        fixture.keys("KEY_ESCAPE", "f", "s", requested.toString(), "KEY_RETURN");
        fixture.run();

        /* Set the filename and clear both dirty flags only after saving. */
        assertThat(ds.getFilename()).isEqualTo(destination.toString());
        assertThat(ds.isChanged()).isFalse();
        assertThat(ds.isJustChanged()).isFalse();
        assertThat(destination).exists();
        assertThat(fixture.dialogues).isEmpty();

        /* Saving again should replace the named file without asking for a destination. */
        Files.writeString(destination, "previous text");
        Action
                .of(FileActions.SaveCurrentDocumentAction.class)
                .execute();
        assertThat(Files.readString(destination)).startsWith("WordGrinder dumpfile v3:");
    }

    /* Confirm an overwrite of the suffixed path rather than of the text entered in the browser. */
    @Test
    public void saveAsChecksTheSuffixedDestination() throws IOException
    {
        Fixture fixture = new Fixture();
        DocumentSet ds = fixture.processor.getDocumentSet();
        ds.setFilename("original.wg");
        ds.setChanged(true);
        Path destination = files
                .newFile("notes.wg")
                .toPath();
        Files.writeString(destination, "original destination");
        Path requested = destination.resolveSibling("notes");
        fixture.keys("KEY_ESCAPE", "f", "a", requested.toString(), "KEY_RETURN", "KEY_ESCAPE");
        fixture.run();

        /* Cancelling the overwrite leaves both the file and the editor state intact. */
        assertThat(fixture.writes).anyMatch(write -> write
                .text()
                .contains("Overwrite file?"));
        assertThat(Files.readString(destination)).isEqualTo("original destination");
        assertThat(ds.getFilename()).isEqualTo("original.wg");
        assertThat(ds.isChanged()).isTrue();
    }

    /* Keep the previous filename and dirty flags when the write fails. */
    @Test
    public void failedSaveAsPreservesEditorState() throws FailedActionException
    {
        Fixture fixture = new Fixture();
        DocumentSet ds = fixture.processor.getDocumentSet();
        ds.setFilename("previous.wg");
        ds.setChanged(true);
        ds.setJustChanged(true);
        Path destination = files
                .getRoot()
                .toPath()
                .resolve("missing")
                .resolve("notes.wg");

        fixture.keys(" ");
        assertThatExceptionOfType(FailedActionException.class).isThrownBy(() -> Action
                .of(FileActions.SaveCurrentDocumentAsAction.class)
                .execute(destination.toString()));
        assertThat(ds.getFilename()).isEqualTo("previous.wg");
        assertThat(ds.isChanged()).isTrue();
        assertThat(ds.isJustChanged()).isTrue();
        assertThat(fixture.dialogues.getLast()).contains("The document could not be saved");
    }

    /* Save a template copy through the File menu without cleaning or renaming the active set. */
    @Test
    public void savesATemplateCopyFromTheMenu() throws IOException
    {
        Fixture fixture = new Fixture();
        Path directory = files
                .getRoot()
                .toPath()
                .resolve("templates");
        fixture.settings.directories.templates = directory.toString();
        DocumentSet ds = fixture.processor.getDocumentSet();
        ds.setFilename("original.wg");
        ds.touch();
        ds.getCurrentDocument().setParagraph(0, fixture.paragraph("template", "text"));

        fixture.keys("KEY_ESCAPE", "f", "m", "example", "KEY_RETURN");
        fixture.run();

        assertThat(ds.getFilename()).isEqualTo("original.wg");
        assertThat(ds.isChanged()).isTrue();
        assertThat(ds.isJustChanged()).isTrue();
        assertThat(Files.readString(directory.resolve("example.wg")))
                .contains("P template text")
                .doesNotContain("\n.name:");
    }

    /* Decline one replacement, then create an unnamed copy from a chosen template. */
    @Test
    public void createsFromASelectedTemplate()
            throws IOException
    {
        Fixture fixture = new Fixture();
        Path directory = files
                .getRoot()
                .toPath();
        fixture.settings.directories.templates = directory.toString();
        DocumentSet template = new DocumentSet();
        template.getCurrentDocument().setParagraph(0, fixture.paragraph("from", "template"));
        DocumentSetSaver.saveTemplate(directory
                .resolve("example.wg")
                .toString(), template);
        DocumentSet original = fixture.processor.getDocumentSet();
        original.touch();

        fixture.keys("KEY_ESCAPE", "f", "c", "n",
                "KEY_ESCAPE", "f", "c", "y", "example.wg", "KEY_RETURN");
        fixture.run();

        DocumentSet ds = fixture.processor.getDocumentSet();
        assertThat(ds.getFilename()).isNull();
        assertThat(ds.isChanged()).isFalse();
        assertThat(ds.getCurrentDocument().getParagraphs()
                .getFirst()
                .getWords()).containsExactly("from", "template");
        assertThat(original.isChanged()).isTrue();
    }

    /* Use default.wg when present and a fresh blank set once it is removed. */
    @Test
    public void createsFromTheDefaultTemplateOrStartsBlank() throws IOException, FailedActionException
    {
        Fixture fixture = new Fixture();
        Path directory = files
                .getRoot()
                .toPath();
        fixture.settings.directories.templates = directory.toString();
        DocumentSet template = new DocumentSet();
        template.getCurrentDocument().setParagraph(0, fixture.paragraph("default", "text"));
        Path filename = directory.resolve("default.wg");
        DocumentSetSaver.saveTemplate(filename.toString(), template);

        fixture.keys("KEY_ESCAPE", "f", "n");
        fixture.run();
        DocumentSet ds = fixture.processor.getDocumentSet();
        assertThat(ds.getFilename()).isNull();
        assertThat(ds.getCurrentDocument().getParagraphs()
                .getFirst()
                .getWords()).containsExactly("default", "text");

        Files.delete(filename);
        TemplateActions.LoadDefaultTemplateAction action = Action.of(TemplateActions.LoadDefaultTemplateAction.class);
        action.execute();
        ds = fixture.processor.getDocumentSet();
        assertThat(ds.getFilename()).isNull();
        assertThat(ds.getCurrentDocument().getParagraphs()
                .getFirst()
                .getWords()).containsExactly("");
    }

    /* Create the platform's default template directory and clear a saved autosave override. */
    @Test
    public void configuresDirectoriesFromTheGlobalSettingsMenu() throws IOException
    {
        Fixture fixture = new Fixture();
        Path config = files
                .getRoot()
                .toPath()
                .resolve("config");
        Path templates = config.resolve("templates");
        doReturn(config.toString())
                .when(Injector.create(System.class))
                .getConfigDirectory();
        fixture.settings.directories.autosaves = config
                .resolve("old-autosaves")
                .toString();

        /* Decline creation once, then confirm it after clearing the optional field. */
        fixture.keys("KEY_ESCAPE", "f", "g", "r", "KEY_RETURN", "n",
                "KEY_DOWN", "KEY_^U", "KEY_RETURN", "y");
        fixture.run();

        assertThat(templates).isDirectory();
        DirectoriesGlobalSettings saved = GlobalSettings.loadGlobalSettings(config.toString()).directories;
        assertThat(saved.templates).isEqualTo(templates.toString());
        assertThat(saved.autosaves).isNull();
    }

    /* Enable all debug fields through the menu and verify the saved options and status bar. */
    @Test
    public void configuresDebuggingOptionsFromTheMenu() throws IOException
    {
        Fixture fixture = new Fixture();
        Document document = fixture.processor.getCurrentDocument();
        document.setParagraph(0, fixture.paragraph(Word.createStyleByte(Word.BOLD) + "é"));
        document.setCursor(document.getCursor().withOffset(2));
        fixture.keys("KEY_ESCAPE", "f", "g", "x", " ", "KEY_DOWN", " ", "KEY_DOWN", " ", "KEY_RETURN");
        fixture.run();

        DebugGlobalSettings saved = GlobalSettings.loadGlobalSettings(files
                .getRoot()
                .toPath()
                .resolve("config")
                .toString()).debug;
        assertThat(saved.memory).isTrue();
        assertThat(saved.location).isTrue();
        assertThat(saved.currentword).isTrue();

        /* Show zero-based UTF-16 offsets and escape the style marker as in a Java string. */
        BuildStatusBarEvent event = new BuildStatusBarEvent();
        fixture.bus.fireEvent(event);
        assertThat(event.fields)
                .extracting(BuildStatusBarEvent.Field::value)
                .contains("0.0.2 / 1.1.2", "\"\\u0018é\"")
                .anyMatch(text -> text.matches("[0-9]+kB"));
    }

    /* Reset GUI defaults, edit the width, and restart the display before saving. */
    @Test
    public void configuresGuiFromTheGlobalSettingsMenu() throws IOException
    {
        Fixture fixture = new Fixture();
        fixture.settings.gui.window_height = 700;
        fixture.settings.gui.font_bold = "old-bold.ttf";

        /* Reset and cancel first, then reset again and commit a new width. */
        fixture.keys("KEY_ESCAPE", "f", "g", "g", "KEY_^R", "KEY_ESCAPE");
        fixture.run();
        assertThat(fixture.settings.gui.window_height).isEqualTo(700);
        fixture.keys("KEY_ESCAPE", "f", "g", "g", "KEY_^R",
                "KEY_^U", "1024", "KEY_RETURN");
        fixture.run();

        /* Verify the display lifecycle and the persisted values. */
        InOrder ordered = inOrder(fixture.screen);
        ordered
                .verify(fixture.screen)
                .deinitScreen();
        ordered
                .verify(fixture.screen)
                .initScreen();
        ordered
                .verify(fixture.screen)
                .sync();
        GuiGlobalSettings saved = GlobalSettings.loadGlobalSettings(files
                .getRoot()
                .toPath()
                .resolve("config")
                .toString()).gui;
        assertThat(saved.window_width).isEqualTo(1024);
        assertThat(saved.window_height).isEqualTo(600);
        assertThat(saved.font_bold).isEqualTo("extras/fonts/FantasqueSansMono-Bold.ttf");
    }

    /* Apply look and feel through the Global settings menu and persist it for the next run. */
    @Test
    public void configuresAndSavesLookAndFeel() throws IOException
    {
        Fixture fixture = new Fixture();
        Path directory = files
                .getRoot()
                .toPath()
                .resolve("config");
        doReturn(directory.toString())
                .when(Injector.create(System.class))
                .getConfigDirectory();

        /* Change every widget, then confirm with RETURN. */
        fixture.keys("KEY_ESCAPE", "f", "g", "l", " ",
                "KEY_DOWN", "KEY_^U", "40",
                "KEY_DOWN", " ", "KEY_DOWN", " ", "KEY_DOWN", " ",
                "KEY_DOWN", "KEY_LEFT", "KEY_DOWN", "KEY_RIGHT", "KEY_RETURN");
        fixture.run();

        /* Reload the settings and check that theme and layout changed immediately. */
        assertThat(fixture.dialogues).isEmpty();
        LookAndFeelGlobalSettings saved = GlobalSettings.loadGlobalSettings(directory.toString()).lookandfeel;
        assertThat(saved.enabled).isTrue();
        assertThat(saved.maxwidth).isEqualTo(40);
        assertThat(saved.terminators).isTrue();
        assertThat(saved.denseparagraphs).isTrue();
        assertThat(saved.fullstopspaces).isTrue();
        assertThat(saved.palette).isEqualTo("Dark");
        assertThat(saved.scrollmode).isEqualTo("Jump");
        assertThat(fixture.ui
                .getPalette()
                .getName()).isEqualTo("Dark");
        assertThat(fixture.processor.getCurrentDocument().wrapWidth).isEqualTo(40);
        assertThat(fixture.processor
                .getDocumentStyles()
                .get("P")
                .firstIndent()).isEqualTo(4);
    }

    /* Reject an invalid width and leave the settings intact when the user cancels. */
    @Test
    public void cancelsLookAndFeelAfterAnInvalidWidth() throws FailedActionException
    {
        Fixture fixture = new Fixture();
        fixture.keys(" ", "KEY_DOWN", "KEY_^U", "19", "KEY_RETURN", " ", "KEY_ESCAPE");

        assertThatExceptionOfType(FailedActionException.class).isThrownBy(() -> Action
                .of(ConfigureLookAndFeelAction.class)
                .execute());
        assertThat(fixture.writes).anyMatch(write -> write
                .text()
                .contains("Parameter error"));
        assertThat(fixture.settings.lookandfeel.enabled).isFalse();
        assertThat(fixture.settings.lookandfeel.maxwidth).isEqualTo(80);
    }

    /* Reject truncated v1 data without replacing the active set. */
    @Test
    public void rejectsTruncatedVersionOneDocumentSet() throws IOException, FailedActionException
    {
        Fixture fixture = new Fixture();
        DocumentSet previous = fixture.processor.getDocumentSet();
        Path file = files
                .newFile("legacy.wg")
                .toPath();
        FileActions.LoadDocumentSetAction action = Action.of(FileActions.LoadDocumentSetAction.class);
        Files.writeString(file, "WordGrinder dumpfile v1: this is not a text file!\n");
        fixture.keys(" ");
        assertThatExceptionOfType(FailedActionException.class).isThrownBy(() -> action.execute(file.toString()));
        assertThat(fixture.processor.getDocumentSet()).isSameAs(previous);
        assertThat(fixture.dialogues.getLast()).contains("Truncated legacy document data");
    }

    /* Install the selected document and complete the lifecycle before the deferred redraw. */
    @Test
    public void changesDocumentSetAndRefreshesEditorState()
    {
        Fixture fixture = new Fixture();
        WordProcessor processor = fixture.processor;
        DocumentSet previous = processor.getDocumentSet();
        DocumentSet replacement = new DocumentSet();
        Document selected = replacement.addDocument("notes");
        selected.setViewMode(ViewMode.WORD_COUNTS);
        replacement.setCurrentDocument(selected);
        fixture.settings.lookandfeel.denseparagraphs = true;
        processor
                .charStyle()
                .setCurrentStyleHint(Word.BOLD, Word.STYLE_ALL);

        /* Observe the new set during registration and the prepared layout during load notification. */
        List<String> events = new ArrayList<>();
        fixture.bus.addEventListener(RegisterAddonsEvent.class, event -> {
            assertThat(processor.getDocumentSet()).isSameAs(replacement);
            assertThat(processor.getCurrentDocument()).isSameAs(selected);
            events.add("register");
        });
        fixture.bus.addEventListener(DocumentLoadedEvent.class, event -> {
            assertThat(selected.wrapWidth).isEqualTo(70);
            assertThat(selected
                    .wrapParagraph(0, processor.getDocumentStyles())
                    .getIndentOfLine(0)).isEqualTo(4);
            events.add("loaded");
        });
        fixture.bus.addEventListener(RedrawEvent.class, event -> events.add("redraw"));

        processor.changeDocumentSet(replacement);
        assertThat(replacement.findDocument("notes")).contains(selected);
        assertThat(selected.getWordCount()).isEqualTo(1);
        assertThat(processor
                .charStyle()
                .getCurrentStyleHint()).isEqualTo(0);
        assertThat(replacement.isChanged()).isFalse();
        assertThat(previous.getCurrentDocument()).isSameAs(previous
                .getDocuments()
                .getFirst());
        assertThat(events).containsExactly("register", "loaded");
        fixture.bus.flushAsyncEvents();
        assertThat(events).containsExactly("register", "loaded", "redraw");
    }

    /* Open the About box from the current menu and dismiss it with Space. */
    @Test
    public void opensAboutFromTheMenu()
    {
        Fixture fixture = new Fixture();
        fixture.keys("KEY_ESCAPE", "f", "z", " ");
        fixture.run();
        List<String> text = fixture.writes
                .stream()
                .map(ScreenWrite::text)
                .toList();
        assertThat(text).contains("About WordGrinder");
        assertThat(text).anyMatch(line -> line.startsWith("WordGrinder "));
        assertThat(text).contains("(c) 2007-2022 David Given");
        assertThat(text).anyMatch(line -> line.startsWith("File format version "));
        assertThat(text).contains("<press SPACE to continue>");
    }

    /* The second half of a heading begins in its configured next style. */
    @Test
    public void splitsParagraphIntoItsNextStyle() throws FailedActionException
    {
        Fixture fixture = new Fixture();
        Document document = fixture.processor.getCurrentDocument();
        document.setParagraph(0,
                fixture
                        .paragraph("heading", "body")
                        .withStyle("H1"));
        document.setCursor(new Position(document.getCursor().paragraph(), 1, document.getCursor().offset()));

        Action
                .of(TypingActions.SplitCurrentParagraphAction.class)
                .execute();
        assertThat(document.getParagraphs()
                .getFirst()
                .getWords()).containsExactly("heading");
        assertThat(document.getParagraphs()
                .getFirst()
                .getStyle()).isEqualTo("H1");
        assertThat(document.getParagraphs()
                .getLast()
                .getWords()).containsExactly("body");
        assertThat(document.getParagraphs()
                .getLast()
                .getStyle()).isEqualTo("P");
        assertThat(document.getCursor().paragraph()).isEqualTo(1);
        assertThat(document.getCursor().word()).isEqualTo(0);
        assertThat(document.getCursor().offset()).isEqualTo(0);
    }

    /* A backward selection includes both endpoint paragraphs in a style change. */
    @Test
    public void changesStylesAcrossASelection() throws FailedActionException
    {
        Fixture fixture = new Fixture();
        Document document = fixture.processor.getCurrentDocument();
        document.setParagraph(0, fixture.paragraph("first"));
        document.addParagraph(fixture.paragraph("second"));
        document.addParagraph(fixture.paragraph("third"));
        document.setMark(new Position(1, 0, 0));
        TypingActions.ChangeParagraphStyleAction action = Action.of(TypingActions.ChangeParagraphStyleAction.class);

        fixture.keys(" ");
        assertThatExceptionOfType(FailedActionException.class).isThrownBy(() -> action.execute("missing"));
        assertThat(fixture.dialogues.getFirst()).startsWith("Unknown paragraph style");
        assertThat(document.getMark().paragraph()).isEqualTo(1);
        action.execute("LN");
        assertThat(document.getParagraphs()
                .stream()
                .map(paragraph -> paragraph.getStyle())
                .toList())
                .containsExactly("LN", "LN", "P");
        assertThat(document.getParagraphs().get(0).getNumber()).isEqualTo(1);
        assertThat(document.getParagraphs().get(1).getNumber()).isEqualTo(2);
        assertThat(document.getMark()).isNull();
    }

    /* Keep the Lua style order and apply dense layout to existing plain text. */
    @Test
    public void updatesDocumentStylesFromLookAndFeel()
    {
        Fixture fixture = new Fixture();
        WordProcessor processor = fixture.processor;
        Map<String, DocumentStyle> styles = processor.getDocumentStyles();
        assertThat(List.copyOf(styles.keySet()))
                .containsExactly("P", "H1", "H2", "H3", "H4", "Q", "LB", "LN", "L", "V", "PRE", "RAW");
        assertThat(styles
                .get("H1")
                .nextStyle()).isEqualTo("P");
        assertThat(styles
                .get("LB")
                .bullet()).isEqualTo("-");
        assertThat(styles
                .get("LN")
                .numbered()).isTrue();

        /* Change the layout setting and verify that the already open document uses it. */
        Document document = processor.getCurrentDocument();
        Paragraph paragraph = document.getParagraphs().getFirst();
        Paragraph.WrapData layout = document.wrapParagraph(0, processor.getDocumentStyles());
        assertThat(layout.getIndentOfLine(0)).isZero();
        assertThat(document.spaceAbove(0, processor.getDocumentStyles())).isEqualTo(1);
        fixture.settings.lookandfeel.denseparagraphs = true;
        processor.updateDocumentStyles();
        assertThat(document.getParagraphs().getFirst()).isSameAs(paragraph);
        assertThat(paragraph.getStyle()).isEqualTo("P");
        assertThat(paragraph.getWords()).containsExactly("");
        assertThat(document.spaceAbove(0, processor.getDocumentStyles())).isEqualTo(0);
        assertThat(document.spaceBelow(0, processor.getDocumentStyles())).isEqualTo(0);
        assertThat(document
                .wrapParagraph(0, processor.getDocumentStyles())
                .getIndentOfLine(0)).isEqualTo(4);
    }

    /* Whitespace separates inserted words while the surrounding text stays in place. */
    @Test
    public void insertsWhitespaceSeparatedTextIntoAParagraph() throws FailedActionException
    {
        Fixture fixture = new Fixture();
        Document document = fixture.processor.getCurrentDocument();
        document.setParagraph(0, fixture.paragraph("ab"));
        document.setCursor(document.getCursor().withOffset(1));
        TypingActions.InsertStringIntoParagraphAction insert = Action.of(TypingActions.InsertStringIntoParagraphAction.class);

        insert.execute(" \t\n");
        assertThat(fixture.processor.getDocumentSet().isChanged()).isFalse();
        insert.execute(" \tfirst\n second  ");
        assertThat(document.getParagraphs()
                .getFirst()
                .getWords()).containsExactly("afirst", "secondb");
        assertThat(document.getCursor().word()).isEqualTo(1);
        assertThat(document.getCursor().offset()).isEqualTo(6);
    }

    /* Both delete directions consume the selection before falling back to character deletion. */
    @Test
    public void deletesSelectionBeforeDeletingACharacterInEitherDirection() throws FailedActionException
    {
        Fixture fixture = new Fixture();
        Document document = fixture.processor.getCurrentDocument();
        TypingActions.DeleteSelectionOrPreviousCharAction previous = Action.of(TypingActions.DeleteSelectionOrPreviousCharAction.class);
        TypingActions.DeleteSelectionOrNextCharAction next = Action.of(TypingActions.DeleteSelectionOrNextCharAction.class);
        document.setParagraph(0, fixture.paragraph("abc"));
        document.setMark(new Position(0, 0, 1));
        document.setCursor(document.getCursor().withOffset(2));

        /* This should delete the selection only. */
        previous.execute();
        assertThat(document.getParagraphs()
                .getFirst()
                .getWords()).containsExactly("ac");

        /* Doing it again will delete the remaining character. */
        previous.execute();
        assertThat(document.getParagraphs()
                .getFirst()
                .getWords()).containsExactly("c");

        document.setParagraph(0, fixture.paragraph("abc"));
        document.setMark(new Position(0, 0, 2));
        document.setCursor(document.getCursor().withOffset(1));

        /* This should delete the selection only. */
        next.execute();
        assertThat(document.getParagraphs()
                .getFirst()
                .getWords()).containsExactly("ac");

        /* Doing it again will delete the remaining character. */
        next.execute();
        assertThat(document.getParagraphs()
                .getFirst()
                .getWords()).containsExactly("a");
    }

    /* Delete a backward selection across paragraphs while preserving the surviving styles. */
    @Test
    public void deletesAcrossParagraphs() throws FailedActionException
    {
        Fixture fixture = new Fixture();
        Document document = fixture.processor.getCurrentDocument();
        String bold = Word.createStyleByte(Word.BOLD);
        String italic = Word.createStyleByte(Word.ITALIC);
        document.setParagraph(0, fixture.paragraph(bold + "abc", "discard"));
        document.addParagraph(fixture.paragraph("discard"));
        document.addParagraph(fixture.paragraph(italic + "xyz", "tail"));
        document.setCursor(document.getCursor().withOffset(2));
        document.setMark(new Position(2, 0, 3));

        TypingActions.DeleteAction action = Action.of(TypingActions.DeleteAction.class);
        action.execute();
        assertThat(document.getParagraphs()).hasSize(1);
        assertThat(document.getParagraphs()
                .getFirst()
                .getWords()).containsExactly(bold + "a" + italic + "z", "tail");
        assertThat(document.getCursor().paragraph()).isEqualTo(0);
        assertThat(document.getCursor().word()).isEqualTo(0);
        assertThat(document.getCursor().offset()).isEqualTo(2);
        assertThat(document.getMark()).isNull();
        assertThat(document.getWordCount()).isEqualTo(2);
        assertThat(fixture.processor.getDocumentSet().isChanged()).isTrue();
        assertThatExceptionOfType(FailedActionException.class).isThrownBy(() -> action.execute());
    }

    /* Cut and paste a backwards selection spanning styled paragraphs. */
    @Test
    public void clipboardAcceleratorsPreserveStyledFragments()
    {
        Fixture fixture = new Fixture();
        Document document = fixture.processor.getCurrentDocument();
        String bold = Word.createStyleByte(Word.BOLD);
        String secondStyle = "H1";
        document.setParagraph(0, fixture.paragraph("before", bold + "a😀", "middle"));
        document.addParagraph(fixture
                .paragraph("xyz", "after")
                .withStyle(secondStyle));
        document.setCursor(new Position(document.getCursor().paragraph(), 1, 2));
        document.setMark(new Position(1, 0, 2));

        /* Cut writes both clipboard flavours and removes the selected text. */
        fixture.keys("KEY_^X");
        fixture.run();
        assertThat(fixture.clipboardContents.text()).isEqualTo("😀 middle\nxy\n");
        assertThat(new String(fixture.clipboardContents.wordgrinderData(), java.nio.charset.StandardCharsets.UTF_8))
                .startsWith(".documents.1.")
                .contains("#1\nP " + bold + "😀 middle\nH1 xy\n.\n");
        assertThat(document.getParagraphs()).hasSize(1);
        assertThat(document.getParagraphs()
                .getFirst()
                .getWords()
                .stream()
                .map(Word::getWordText))
                .containsExactly("before", "az", "after");

        /* Paste prefers the rich payload, restores paragraph styles and leaves the cursor at the join. */
        fixture.clipboardContents = new Clipboard.Contents("ignored", fixture.clipboardContents.wordgrinderData());
        fixture.keys("KEY_^V");
        fixture.run();
        assertThat(document.getParagraphs()).hasSize(2);
        assertThat(document.getParagraphs()
                .getFirst()
                .getWords()).containsExactly("before", bold + "a😀", "middle");
        assertThat(document.getParagraphs()
                .getLast()
                .getStyle()).isEqualTo(secondStyle);
        assertThat(document.getParagraphs()
                .getLast()
                .getWords()).containsExactly("xyz", "after");
        assertThat(document.getCursor().paragraph()).isEqualTo(1);
        assertThat(document.getCursor().offset()).isEqualTo(2);
    }

    /* Plain text from another application replaces the selection and retains blank lines. */
    @Test
    public void pastesPlainTextWhenRichDataIsAbsent()
    {
        Fixture fixture = new Fixture();
        Document document = fixture.processor.getCurrentDocument();
        document.setParagraph(0, fixture.paragraph("leftDELETEright"));
        document.setCursor(document.getCursor().withOffset(10));
        document.setMark(new Position(0, 0, 4));
        fixture.clipboardContents = new Clipboard.Contents("one   two\r\n\r\n😀", null);

        /* Use the Edit menu's Paste shortcut. */
        fixture.keys("KEY_^V");
        fixture.run();
        assertThat(document.getParagraphs()).hasSize(3);
        assertThat(document.getParagraphs()
                .get(0)
                .getWords()).containsExactly("leftone", "two");
        assertThat(document.getParagraphs()
                .get(1)
                .getWords()).containsExactly("");
        assertThat(document.getParagraphs()
                .get(2)
                .getWords()).containsExactly("😀right");
        assertThat(document.getCursor().offset()).isEqualTo(2);
        assertThat(document.getMark()).isNull();
    }

    /* Copy leaves document text unchanged, and a bad paste cannot delete a selection. */
    @Test
    public void copyAndFailedPastePreserveDocumentText()
    {
        Fixture fixture = new Fixture();
        Document document = fixture.processor.getCurrentDocument();
        document.setParagraph(0, fixture.paragraph("abc"));
        document.setMark(new Position(0, 0, 1));
        document.setCursor(document.getCursor().withOffset(2));
        fixture.keys("KEY_^C");
        fixture.run();
        assertThat(fixture.clipboardContents.text()).isEqualTo("b\n");
        assertThat(document.getParagraphs()
                .getFirst()
                .getWords()).containsExactly("abc");
        assertThat(document.getMark()).isNull();
        assertThat(fixture.processor.getDocumentSet().isChanged()).isFalse();

        /* Reject malformed rich data before attempting to replace the selection. */
        document.setMark(new Position(0, 0, 1));
        fixture.clipboardContents = new Clipboard.Contents(null, new byte[]{'!'});
        fixture.keys("KEY_^V");
        fixture.run();
        assertThat(document.getParagraphs()
                .getFirst()
                .getWords()).containsExactly("abc");
        assertThat(document.getMark().offset()).isEqualTo(1);
        assertThat(fixture.processor.getDocumentSet().isChanged()).isFalse();
    }

    /* Exercise checkpoints and both history commands through the real key bindings. */
    @Test
    public void undoAndRedoRestoreTextAndCursor()
    {
        Fixture fixture = new Fixture();
        Document document = fixture.processor.getCurrentDocument();
        fixture.keys("a", "KEY_RETURN", "b", "KEY_^Z", "KEY_^Z");
        fixture.run();

        /* Undo the final insertion and the paragraph split. */
        assertThat(document.getParagraphs()).hasSize(1);
        assertThat(document.getParagraphs()
                .getFirst()
                .getWords()).containsExactly("a");
        assertThat(document.getCursor().paragraph()).isZero();
        assertThat(document.getCursor().offset()).isEqualTo(1);
        assertThat(document.getWordCount()).isEqualTo(1);

        /* Redo both changes and check that the restored layout has the current word count. */
        fixture.keys("KEY_^Y", "KEY_^Y");
        fixture.run();
        assertThat(document.getParagraphs()).hasSize(2);
        assertThat(document.getParagraphs()
                .getLast()
                .getWords()).containsExactly("b");
        assertThat(document.getCursor().paragraph()).isEqualTo(1);
        assertThat(document.getCursor().offset()).isEqualTo(1);
        assertThat(document.getWordCount()).isEqualTo(2);
        assertThat(fixture.processor.getDocumentSet().isChanged()).isTrue();
    }

    /* Avoid duplicate snapshots and start a new history branch after undo. */
    @Test
    public void checkpointIgnoresCursorMovementAndDiscardsRedoOnNewEdit() throws FailedActionException
    {
        Fixture fixture = new Fixture();
        Document document = fixture.processor.getCurrentDocument();
        UndoAddon.CheckpointAction checkpoint = Action.of(UndoAddon.CheckpointAction.class);
        document.setParagraph(0, fixture.paragraph("start"));
        checkpoint.execute();
        document.setCursor(document.getCursor().withOffset(1));
        checkpoint.execute();
        assertThat(document.undoStack).hasSize(1);

        /* Undo restores the checkpoint cursor and clears all selection coordinates. */
        Action
                .of(TypingActions.InsertStringIntoWordAction.class)
                .execute("abc");
        document.setMark(new Position(0, 0, 1));
        document.setStickySelection(true);
        Action
                .of(UndoAddon.UndoAction.class)
                .execute();
        assertThat(document.getCursor().offset()).isZero();
        assertThat(document.getMark()).isNull();
        assertThat(document.isStickySelection()).isFalse();

        /* A new checkpoint and edit remove the abandoned redo branch. */
        checkpoint.execute();
        Action
                .of(TypingActions.InsertStringIntoWordAction.class)
                .execute("x");
        assertThatExceptionOfType(FailedActionException.class).isThrownBy(() -> Action
                .of(UndoAddon.RedoAction.class)
                .execute());
        assertThat(document.getParagraphs()
                .getFirst()
                .getWords()).containsExactly("xstart");
    }

    /* Typing replaces an ordinary selection and preserves the preceding word boundary. */
    @Test
    public void typingReplacesOnlyNonStickySelections() throws FailedActionException
    {
        Fixture fixture = new Fixture();
        Document document = fixture.processor.getCurrentDocument();
        document.setParagraph(0, fixture.paragraph("one", "discard", "three"));
        document.setMark(new Position(0, 1, 0));
        document.setCursor(new Position(document.getCursor().paragraph(), 2, 2));

        /* Sticky. This should *not* delete the selection. */
        document.setStickySelection(true);
        Action
                .of(TypingActions.TypeWhileSelectedAction.class)
                .execute();
        assertThat(document.getParagraphs()
                .getFirst()
                .getWords()).containsExactly("one", "discard", "three");
        assertThat(document.getMark().paragraph()).isEqualTo(0);

        /* Non-sticky. This should delete the selection before inserting the typed character. */
        document.setStickySelection(false);
        fixture.keys("X");
        fixture.run();
        assertThat(document.getParagraphs()
                .getFirst()
                .getWords()).containsExactly("one", "Xree");
        assertThat(document.getCursor().word()).isEqualTo(1);
        assertThat(document.getCursor().offset()).isEqualTo(1);
        assertThat(document.getMark()).isNull();
    }

    /* Splitting preserves the typing hint and the styles of the text on either side. */
    @Test
    public void splitsAndInsertsWithTheCurrentTypingStyle() throws FailedActionException
    {
        Fixture fixture = new Fixture();
        Document document = fixture.processor.getCurrentDocument();
        String italic = Word.createStyleByte(Word.ITALIC);
        String bold = Word.createStyleByte(Word.BOLD);
        String normal = Word.createStyleByte(0);
        document.setParagraph(0, fixture.paragraph("a" + italic + "bc", "tail"));
        document.setCursor(document.getCursor().withOffset(1));
        fixture.bus.fireAsyncEvent(RedrawEvent.INSTANCE);
        fixture.bus.flushAsyncEvents();
        Action
                .of(TypingActions.SetStyleAction.class)
                .execute("b");

        /* Set the cursor between the style markers before the original right-hand text. */
        Action
                .of(TypingActions.SplitCurrentWordAction.class)
                .execute();
        assertThat(document.getParagraphs()
                .getFirst()
                .getWords())
                .containsExactly("a", bold + normal + italic + "bc", "tail");
        assertThat(document.getCursor().word()).isEqualTo(1);
        assertThat(document.getCursor().offset()).isEqualTo(1);
        assertThat(fixture.processor
                .charStyle()
                .getCurrentStyleHint()).isEqualTo(Word.BOLD);

        /* Insertion replaces the temporary markers while keeping the original text italic. */
        Action
                .of(TypingActions.InsertStringIntoWordAction.class)
                .execute("😀");
        assertThat(document.getParagraphs()
                .getFirst()
                .getWords()).containsExactly("a", bold + "😀" + italic + "bc", "tail");
        assertThat(document.getCursor().offset()).isEqualTo(3);
        assertThat(document.getWordCount()).isEqualTo(3);
        assertThat(fixture.processor.getDocumentSet().isChanged()).isTrue();
    }

    /* Keep typing overrides until the cursor moves and report the result in the status bar. */
    @Test
    public void tracksTypingStyleThroughMovesAndOverrides() throws FailedActionException
    {
        Fixture fixture = new Fixture();
        Document document = fixture.processor.getCurrentDocument();
        document.setParagraph(0, fixture.paragraph(
                Word.createStyleByte(Word.BOLD) + "first" + Word.createStyleByte(0), "next"));
        TypingActions.SetStyleAction setStyle = Action.of(TypingActions.SetStyleAction.class);

        /* Moving to the start of the next word uses the style on the left. */
        document.setCursor(new Position(document.getCursor().paragraph(), 1, document.getCursor().offset()));
        fixture.bus.fireAsyncEvent(RedrawEvent.INSTANCE);
        fixture.bus.flushAsyncEvents();
        assertThat(fixture.processor
                .charStyle()
                .getCurrentStyleHint()).isEqualTo(Word.BOLD);

        /* An ordinary redraw leaves the manual override in place. */
        setStyle.execute("i");
        fixture.bus.fireAsyncEvent(RedrawEvent.INSTANCE);
        fixture.bus.flushAsyncEvents();
        BuildStatusBarEvent statusBar = new BuildStatusBarEvent();
        fixture.bus.fireEvent(statusBar);
        assertThat(statusBar.fields).contains(new BuildStatusBarEvent.Field(110, "IB."));

        /* Another cursor move replaces the override with the document style. */
        document.setCursor(document.getCursor().withOffset(1));
        fixture.bus.fireAsyncEvent(RedrawEvent.INSTANCE);
        fixture.bus.flushAsyncEvents();
        assertThat(fixture.processor
                .charStyle()
                .getCurrentStyleHint()).isEqualTo(0);
        setStyle.execute("u");
        assertThat(fixture.processor
                .charStyle()
                .getCurrentStyleHint()).isEqualTo(Word.UNDERLINE);
        setStyle.execute("o");
        assertThat(fixture.processor
                .charStyle()
                .getCurrentStyleHint()).isEqualTo(0);
    }

    /* Move through wrapped lines and use the actual screen row and page positions. */
    @Test
    public void navigatesWrappedLinesAndDisplayedPageBoundaries() throws FailedActionException
    {
        Fixture fixture = new Fixture();
        Document document = fixture.processor.getCurrentDocument();
        document.setParagraphs(List.of(fixture.paragraph("aa", "bb", "cc", "dd")));
        fixture.settings.lookandfeel.enabled = true;
        fixture.settings.lookandfeel.maxwidth = 8;
        document.setCursor(new Position(document.getCursor().paragraph(), 1, 1));
        Action
                .of(RedrawScreenAction.class)
                .execute();

        /* Preserve the visual column while moving down to the second line and back. */
        Action
                .of(NavigationActions.GotoNextLineAction.class)
                .execute();
        assertThat(document.getCursor().word()).isEqualTo(3);
        assertThat(document.getCursor().offset()).isEqualTo(1);
        Action
                .of(NavigationActions.GotoPreviousLineAction.class)
                .execute();
        assertThat(document.getCursor().word()).isEqualTo(1);
        assertThat(document.getCursor().offset()).isEqualTo(1);

        /* Move through page boundaries and locate a word by its drawn screen coordinates. */
        Action
                .of(NavigationActions.GotoNextPageAction.class)
                .execute();
        assertThat(document.getCursor().word()).isEqualTo(3);
        Action
                .of(NavigationActions.GotoPreviousPageAction.class)
                .execute();
        assertThat(document.getCursor().word()).isEqualTo(1);
        Action
                .of(NavigationActions.GotoXYPositionAction.class)
                .execute(38, 12);
        assertThat(document.getCursor().word()).isEqualTo(2);
        assertThat(document.getCursor().offset()).isEqualTo(1);
        Action
                .of(NavigationActions.GotoEndOfLineAction.class)
                .execute();
        assertThat(document.getCursor().word()).isEqualTo(3);
        assertThat(document.getCursor().offset()).isEqualTo(2);
        Action
                .of(NavigationActions.GotoBeginningOfLineAction.class)
                .execute();
        assertThat(document.getCursor().word()).isEqualTo(2);
        assertThat(document.getCursor().offset()).isEqualTo(0);
    }

    /* Switching documents refreshes their layout and word count. */
    @Test
    public void switchesToAnIndexedDocument() throws FailedActionException
    {
        Fixture fixture = new Fixture();
        DocumentSet ds = fixture.processor.getDocumentSet();
        Document next = ds.addDocument("notes");
        next.setViewMode(ViewMode.PARAGRAPH_NUMBERS);
        next.setParagraph(0, fixture.paragraph("one", "two"));

        DocumentSetActions.ChangeDocumentAction action = Action.of(DocumentSetActions.ChangeDocumentAction.class);
        action.execute("notes");
        assertThat(ds.getCurrentDocument()).isSameAs(next);
        assertThat(next.getWordCount()).isEqualTo(2);
        assertThat(next.wrapWidth).isEqualTo(74);
        assertThatExceptionOfType(FailedActionException.class).isThrownBy(() -> action.execute("absent"));
        assertThat(ds.getCurrentDocument()).isSameAs(next);
    }

    /* Draw the document around its scroll anchor and retain the visible row positions. */
    @Test
    public void redrawPlacesCursorAndMarksAcrossParagraphs() throws FailedActionException
    {
        Fixture fixture = new Fixture();
        Document document = fixture.processor.getCurrentDocument();
        /* Use a style with no inter-paragraph spacing to test adjacent screen rows. */
        document.setParagraphs(List.of(fixture
                        .paragraph("ab")
                        .withStyle("PRE"),
                fixture
                        .paragraph("cd")
                        .withStyle("PRE")));
        fixture.settings.lookandfeel.scrollmode = "Jump";
        fixture.settings.lookandfeel.terminators = true;
        document.redrawParagraph = 0;
        document.redrawWord = 0;
        document.setMark(new Position(0, 0, 1));
        document.setCursor(new Position(1, document.getCursor().word(), 1));

        /* Keep the anchor while the cursor is visible, and draw the selection between them. */
        Action
                .of(RedrawScreenAction.class)
                .execute();
        assertThat(document.redrawParagraph).isEqualTo(0);
        assertThat(fixture.cursor).isEqualTo(new ScreenWrite(6, 12, ""));
        assertThat(fixture.processor.getPositionOfLine(11)).isEqualTo(new RedrawScreenAction.LinePosition(0, 0, 1));
        assertThat(fixture.processor.getPositionOfLine(12)).isEqualTo(new RedrawScreenAction.LinePosition(1, 0, 1));
        assertThat(document.topParagraph).isEqualTo(0);
        assertThat(document.bottomParagraph).isEqualTo(1);
        assertThat(fixture.reversedGlyphs)
                .containsExactly(new ScreenWrite(6, 11, "b"), new ScreenWrite(5, 12, "c"));
        assertThat(fixture.writes).contains(new ScreenWrite(1, 10, "-".repeat(78)));
        assertThat(fixture.writes).contains(new ScreenWrite(1, 13, "-".repeat(78)));

        /* Use the Unicode variants when the screen supports them. */
        fixture.unicode = true;
        fixture.writes.clear();
        Action
                .of(RedrawScreenAction.class)
                .execute();
        assertThat(fixture.writes).contains(new ScreenWrite(0, 8, "₀"));
        assertThat(fixture.writes).contains(new ScreenWrite(1, 10, "▔".repeat(78)));
        assertThat(fixture.writes).contains(new ScreenWrite(1, 13, "▁".repeat(78)));
    }

    /* Render ordered add-on fields and reserve the bottom row only when the bar is shown. */
    @Test
    public void redrawBuildsStatusBarAndPositionsMessagesAboveIt() throws FailedActionException
    {
        Fixture fixture = new Fixture();
        DocumentSet ds = fixture.processor.getDocumentSet();
        ds.setFilename("drafts\\novel.wg");
        ds.setChanged(true);
        ds.getCurrentDocument().recountWords();

        /* Supply a field to exercise the synchronous build event and priority sorting. */
        int[] builds = {0};
        fixture.bus.addEventListener(BuildStatusBarEvent.class, event -> {
            builds[0]++;
            event.fields.add(new BuildStatusBarEvent.Field(200, "Words: 5"));
        });
        fixture.processor.nonmodalMessage("Saved");
        RedrawScreenAction redraw = Action.of(RedrawScreenAction.class);
        redraw.execute();

        /* Check the two alignments and the message row below the document. */
        String details = "  │ 1 word │ P: 1/1 │ ... │ Words: 5";
        assertThat(fixture.writes)
                .containsExactly(new ScreenWrite(0, 23, "novel.wg[main] CHANGED"),
                        new ScreenWrite(80 - details.length(), 23, details),
                        new ScreenWrite(0, 22, "Saved"));
        assertThat(builds[0]).isEqualTo(1);

        /* Hiding the status bar frees its row and skips field collection. */
        ds.setStatusBar(false);
        fixture.writes.clear();
        redraw.execute();
        assertThat(fixture.writes).containsExactly(new ScreenWrite(0, 23, "Saved"));
        assertThat(builds[0]).isEqualTo(1);
    }

    /* New editors can navigate immediately with the cursor on a blank word. */
    @Test
    public void startsWithOneSelectedDocumentAndOneBlankParagraph() throws FailedActionException
    {
        Fixture fixture = new Fixture();
        DocumentSet ds = fixture.processor.getDocumentSet();
        Document current = fixture.processor.getCurrentDocument();

        /* Use the same document for the selection, list and name index. */
        assertThat(ds.getDocuments()).containsExactly(current);
        assertThat(ds.findDocument("main")).contains(current);
        assertThat(current.getParagraphs()).hasSize(1);
        assertThat(current.getParagraphs()
                .getFirst()
                .getWords()).containsExactly("");
        new NavigationActions.GotoEndOfDocumentAction(fixture.processor, fixture.bus).execute();
        assertThat(current.getCursor().offset()).isEqualTo(0);
    }

    /* A selection starting at index zero is distinct from an unset mark. */
    @Test
    public void setsAndClearsMarkAtDocumentStart() throws FailedActionException
    {
        Fixture fixture = new Fixture();
        Document document = fixture.processor.getCurrentDocument();
        assertThat(document.getMark()).isNull();
        new ApplicationActions.SetMarkAction(fixture.processor, fixture.bus).execute();
        assertThat(document.getMark().paragraph()).isEqualTo(0);
        assertThat(document.getMark().word()).isEqualTo(0);
        assertThat(document.getMark().offset()).isEqualTo(0);
        new ApplicationActions.UnsetMarkAction(fixture.processor, fixture.bus).execute();
        assertThat(document.getMark()).isNull();
    }

    /* Preserve zero-based offsets while moving over supplementary Unicode characters. */
    @Test
    public void navigationMovesOverCodePointsAndAcrossParagraphs() throws FailedActionException
    {
        Fixture fixture = new Fixture();
        Document document = fixture.processor.getCurrentDocument();
        document.setParagraph(0, fixture.paragraph("first", "😀z"));
        document.addParagraph(fixture.paragraph("last"));
        document.setCursor(new Position(document.getCursor().paragraph(), 1, document.getCursor().offset()));

        /* Moving back within the second word must stay in that word. */
        new NavigationActions.GotoNextCharAction(fixture.processor, fixture.bus).execute();
        assertThat(document.getCursor().offset()).isEqualTo(2);
        new NavigationActions.GotoPreviousWordAction(fixture.processor, fixture.bus).execute();
        assertThat(document.getCursor().word()).isEqualTo(1);
        assertThat(document.getCursor().offset()).isEqualTo(0);

        /* A wrapped character move at the end of the word enters the next paragraph. */
        new NavigationActions.GotoEndOfWordAction(fixture.processor, fixture.bus).execute();
        new NavigationActions.GotoNextCharWAction(fixture.processor, fixture.bus).execute();
        assertThat(document.getCursor().paragraph()).isEqualTo(1);
        assertThat(document.getCursor().word()).isEqualTo(0);
        assertThat(document.getCursor().offset()).isEqualTo(0);
        assertThatExceptionOfType(FailedActionException.class).isThrownBy(() -> new NavigationActions.GotoNextParagraphAction(
                fixture.processor, fixture.bus).execute());
    }

    /* Join styled text across a paragraph boundary and mark the document set dirty. */
    @Test
    public void navigationDeletesAcrossParagraphBoundaries() throws FailedActionException
    {
        Fixture fixture = new Fixture();
        Document document = fixture.processor.getCurrentDocument();
        String bold = Word.createStyleByte(Word.BOLD);
        document.setParagraph(0, fixture.paragraph(bold + "first"));
        document.addParagraph(fixture.paragraph("second", "third"));
        document.setCursor(document.getCursor().withOffset(bold.length() + "first".length()));

        /* Delete at the word end to merge it with the first word of the next paragraph. */
        new TypingActions.DeleteNextCharAction(fixture.processor, fixture.bus).execute();
        assertThat(document.getParagraphs()).hasSize(1);
        assertThat(document.getParagraphs()
                .getFirst()
                .getWords())
                .containsExactly(bold + "first" + Word.createStyleByte(0) + "second", "third");
        assertThat(document.getCursor().offset()).isEqualTo(bold.length() + "first".length());
        assertThat(fixture.processor.getDocumentSet().isChanged()).isTrue();
        assertThat(fixture.processor.getDocumentSet().isJustChanged()).isTrue();
    }

    /* Flush deferred events before waiting and defer idle redraws until the next loop pass. */
    @Test
    public void dispatchesEventsAndRedrawsAfterIdle()
    {
        Fixture fixture = new Fixture();
        List<String> events = new ArrayList<>();
        fixture.bus.addEventListener(ChangedEvent.class, event -> events.add("changed"));
        fixture.bus.addEventListener(WaitingForUserEvent.class, event -> events.add("waiting"));
        fixture.bus.addEventListener(
                IdleEvent.class, event -> {
                    events.add("idle");
                    fixture.idling = false;
                    fixture.bus.fireAsyncEvent(RedrawEvent.INSTANCE);
                    assertThat(fixture.redraws).isEqualTo(1);
                });
        fixture.bus.addEventListener(
                KeyTypedEvent.class, event -> {
                    assertThat(fixture.redraws).isEqualTo(1);
                    events.add(event.value);
                    event.value = "replacement";
                });
        fixture.bus.fireAsyncEvent(new ChangedEvent());
        fixture.idling = true;
        fixture.keys("x");
        fixture.run();
        assertThat(events).containsExactly("changed", "waiting", "idle", "x", "waiting");
        assertThat(fixture.processor.getCurrentDocument().getParagraphs()
                .getFirst()
                .getWords())
                .containsExactly("replacement");
        assertThat(fixture.redraws).isEqualTo(2);
    }

    /* Master bindings consume input and closing the menu queues a redraw. */
    @Test
    public void masterBindingsOverrideTypingAndMenuCloseQueuesRedraw()
    {
        Fixture fixture = new Fixture();
        List<String> typed = new ArrayList<>();
        fixture.bus.addEventListener(KeyTypedEvent.class, event -> typed.add(event.value));
        fixture.keys(
                "KEY_RESIZE",
                " ",
                "KEY_RETURN",
                "KEY_ESCAPE",
                "KEY_ESCAPE",
                "KEY_MENU",
                "KEY_QUIT",
                "KEY_REDRAW");
        fixture.run();
        assertThat(typed).isEmpty();
        Document document = fixture.processor.getCurrentDocument();
        assertThat(document.getParagraphs()).hasSize(2);
        assertThat(document.getParagraphs()
                .getFirst()
                .getWords()).containsExactly("", "");
        assertThat(document.getParagraphs()
                .getLast()
                .getWords()).containsExactly(Word.createStyleByte(0));
        assertThat(document.getCursor().paragraph()).isEqualTo(1);
        assertThat(fixture.dialogues).isEmpty();
        assertThat(fixture.redraws).isEqualTo(7);
    }

    /* Check default, centred and visible document margins on an 80-column screen. */
    @Test
    public void resizeSetsDocumentWrapWidth() throws FailedActionException
    {
        Fixture fixture = new Fixture();
        ResizeScreenAction resize = Action.of(ResizeScreenAction.class);
        Document document = fixture.processor.getCurrentDocument();
        resize.execute();
        assertThat(document.wrapWidth).isEqualTo(80);

        /* Centre the paper, rounding the margin down for an odd maximum width. */
        fixture.settings.lookandfeel.enabled = true;
        fixture.settings.lookandfeel.maxwidth = 61;
        resize.execute();
        assertThat(document.wrapWidth).isEqualTo(62);

        /* A visible document margin gets two extra columns on each side. */
        fixture.settings.lookandfeel.maxwidth = 77;
        document.setViewMode(ViewMode.WORD_COUNTS);
        resize.execute();
        assertThat(document.wrapWidth).isEqualTo(70);
    }

    /* Select margin modes through the menu and grow the number field after editing. */
    @Test
    public void marginModesUpdateWidthAndMarkTheSetChanged() throws FailedActionException
    {
        Fixture fixture = new Fixture();
        Document document = fixture.processor.getCurrentDocument();
        for (int i = 1; i < 9; i++)
            document.addParagraph(fixture.paragraph("text"));

        /* Selecting the numbered margin reserves one digit for nine paragraphs. */
        fixture.keys("KEY_ESCAPE", "s", "m", "n");
        fixture.run();
        assertThat(document.getViewMode()).isSameAs(ViewMode.PARAGRAPH_NUMBERS);
        assertThat(document.getMargin()).isEqualTo(1);
        assertThat(document.wrapWidth).isEqualTo(74);
        assertThat(fixture.processor.getDocumentSet().isChanged()).isTrue();
        assertThat(fixture.processor.getDocumentSet().isJustChanged()).isTrue();

        /* Splitting a paragraph grows the margin at the next redraw. */
        fixture.keys("KEY_RETURN");
        fixture.run();
        assertThat(document.getParagraphs()).hasSize(10);
        assertThat(document.getMargin()).isEqualTo(2);
        assertThat(document.wrapWidth).isEqualTo(72);

        /* The style and word count modes reserve three columns. Hiding restores full width. */
        ApplicationActions.SetViewModeAction action = Action.of(ApplicationActions.SetViewModeAction.class);
        action.execute(ViewMode.PARAGRAPH_STYLES);
        assertThat(document.getMargin()).isEqualTo(3);
        action.execute(ViewMode.WORD_COUNTS);
        assertThat(document.getMargin()).isEqualTo(3);
        action.execute(ViewMode.HIDDEN);
        assertThat(document.getMargin()).isZero();
        assertThat(document.wrapWidth).isEqualTo(80);
    }

    /* Verify that the injected quit action requests a successful process exit. */
    @Test
    public void terminateProgramRequestsSuccessfulExit() throws FailedActionException
    {
        Fixture fixture = new Fixture();
        Action
                .of(TerminateProgramAction.class)
                .execute();
        assertThat(fixture.exitStatuses).containsExactly(0);
    }

    /* Unknown keys replace dismissed messages; resizing retains the current warning. */
    @Test
    public void messagesSurviveResizeAndAreDismissedByOtherInput()
    {
        Fixture fixture = new Fixture();
        int[] waits = {0};
        fixture.bus.addEventListener(
                WaitingForUserEvent.class, event -> {
                    if (++waits[0] == 3)
                    {
                        /* Repaint the retained warning before the next input dismisses it. */
                        int redraws = fixture.redraws;
                        fixture.bus.fireEvent(RedrawEvent.INSTANCE);
                        assertThat(fixture.redraws).isEqualTo(redraws + 1);
                    }
                });
        fixture.keys("KEY_UNKNOWN", "KEY_RESIZE", "x", "KEY_REDRAW");
        fixture.run();
        assertThat(fixture.messageWrites())
                .containsExactly(
                        "Welcome to WordGrinder! Press ESC to show the menu.",
                        "UNKNOWN is not bound --- try ESCAPE for a menu",
                        "UNKNOWN is not bound --- try ESCAPE for a menu",
                        "UNKNOWN is not bound --- try ESCAPE for a menu");
        assertThat(fixture.redraws).isEqualTo(6);
    }

    /* Default cursor keys work before the menu has been opened. */
    @Test
    public void cursorKeysUseMenuAccelerators()
    {
        Fixture fixture = new Fixture();
        Document document = fixture.processor.getCurrentDocument();
        document.setParagraph(0, fixture.paragraph("abcd"));

        fixture.keys("KEY_RIGHT", "KEY_RIGHT", "KEY_LEFT");
        fixture.run();

        assertThat(document.getCursor().offset()).isEqualTo(1);
        assertThat(fixture.messageWrites()).noneMatch(message -> message.contains("is not bound"));
    }

    /* A document set can bind a different key to a navigation command. */
    @Test
    public void usesTheDocumentSetsCustomAccelerators()
    {
        Fixture fixture = new Fixture();
        DocumentSet ds = fixture.processor.getDocumentSet();
        ds.getCurrentDocument().setParagraph(0, fixture.paragraph("abcd"));
        ds.getMenu().accelerators.put("F7", "ZR");
        ds.getMenu().accelerators.put("ZR", "F7");

        fixture.keys("KEY_F7");
        fixture.run();

        assertThat(ds.getCurrentDocument().getCursor().offset()).isEqualTo(1);
    }

    /* Multiple queued messages appear newest first from the bottom upwards. */
    @Test
    public void messagesQueueOneRedrawAndStackAboveTheWelcomeMessage()
    {
        Fixture fixture = new Fixture();
        fixture.processor.nonmodalMessage("first");
        fixture.processor.nonmodalMessage("second");
        fixture.run();
        assertThat(fixture.messageWrites())
                .containsExactly("Welcome to WordGrinder! Press ESC to show the menu.", "second", "first");
        assertThat(fixture.redraws).isEqualTo(1);
    }

    /* Mouse events bypass text dispatch, and system quit requests are cancelled after input. */
    @Test
    public void handlesMouseAndCancelsQuitRequests() throws FailedActionException
    {
        Fixture fixture = new Fixture();
        List<String> typed = new ArrayList<>();
        fixture.bus.addEventListener(KeyTypedEvent.class, event -> typed.add(event.value));
        fixture.input.addAll(List.of(
                new MouseInputEvent(2, 3, true, true),
                new MouseInputEvent(4, 5, true, false),
                new MouseInputEvent(4, 5, false, false)));
        fixture.keys("z");
        fixture.ui.requestQuit();

        /* Record mouse dispatch independently of the unimplemented navigation command. */
        List<String> positions = new ArrayList<>();
        NavigationActions.GotoXYPositionAction gotoPosition = mock(NavigationActions.GotoXYPositionAction.class);
        doAnswer(invocation -> {
            positions.add(invocation.getArgument(0) + "," + invocation.getArgument(1));
            return null;
        })
                .when(gotoPosition)
                .execute(anyInt(), anyInt());
        Injector.bindInstance(NavigationActions.GotoXYPositionAction.class, gotoPosition);
        try
        {
            fixture.run();
        }
        finally
        {
            Injector.removeBindingForTesting(NavigationActions.GotoXYPositionAction.class);
        }

        /* Press and drag move the cursor, and printable input still reaches the event bus. */
        assertThat(positions).containsExactly("2,3", "4,5");
        assertThat(typed).containsExactly("z");
        assertThat(fixture.ui.isQuitting()).isFalse();
    }

    /* An event-handler failure opens the recovery dialogue, then resumes the event loop. */
    @Test
    public void reportsInternalErrorsAndContinues()
    {
        Fixture fixture = new Fixture();
        List<String> typed = new ArrayList<>();
        fixture.bus.addEventListener(
                KeyTypedEvent.class, event -> {
                    if (event.value.equals("a"))
                        throw new IllegalStateException("test failure");
                    typed.add(event.value);
                });
        fixture.keys("a", " ", "b");
        fixture.run();
        assertThat(typed).containsExactly("b");
        assertThat(fixture.dialogues).hasSize(1);
        assertThat(fixture.dialogues.getFirst())
                .startsWith("Internal error!\nSomething went wrong")
                .contains("IllegalStateException: test failure");

        /* The real form redraws its backdrop and the editor redraws after it closes. */
        assertThat(fixture.redraws).isEqualTo(4);
    }

    /* Exercise both File menu entries and keep document order, names and selection in sync. */
    @Test
    public void managesDocumentsFromTheFileMenu()
    {
        Fixture fixture = new Fixture();
        DocumentSet ds = fixture.processor.getDocumentSet();

        /* Add from the File menu and manager, then move, rename and delete in the manager. */
        fixture.keys("KEY_ESCAPE", "f", "b", "First", "KEY_RETURN",
                "KEY_ESCAPE", "f", "d", "n", "Second", "KEY_RETURN",
                "u", "r", "KEY_^U", "Renamed", "KEY_RETURN",
                "KEY_DOWN", "x", "y", "KEY_RETURN");
        fixture.run();

        assertThat(ds.getDocuments())
                .extracting(document -> document.getName())
                .containsExactly("main", "Renamed");
        assertThat(ds.getCurrentDocument()).isSameAs(ds
                .getDocuments()
                .getLast());
        assertThat(ds.findDocument("First")).isEmpty();
        assertThat(ds.findDocument("Second")).isEmpty();
        assertThat(ds.findDocument("Renamed")).contains(ds.getCurrentDocument());
        assertThat(ds.isChanged()).isTrue();
        assertThat(fixture.dialogues).isEmpty();
    }

    /* Keep duplicate-name lookups in document order and protect the list from direct edits. */
    @Test
    public void keepsDocumentLookupInOrder()
    {
        Fixture fixture = new Fixture();
        DocumentSet ds = fixture.processor.getDocumentSet();
        List<Document> documents = ds.getDocuments();
        Document first = ds.addDocument("duplicate");
        Document second = ds.addDocument("duplicate");
        assertThat(ds.findDocument("duplicate")).contains(first);
        assertThatExceptionOfType(UnsupportedOperationException.class)
                .isThrownBy(() -> documents.remove(first));

        /* Reordering, renaming and removing the first match each update the lookup. */
        assertThat(ds.moveDocument(second, -1)).isTrue();
        assertThat(documents).endsWith(second, first);
        assertThat(ds.findDocument("duplicate")).contains(second);
        ds.renameDocument(second, "renamed");
        assertThat(ds.findDocument("renamed")).contains(second);
        assertThat(ds.findDocument("duplicate")).contains(first);
        ds.renameDocument(second, "duplicate");
        ds.removeDocument(second);
        assertThat(ds.findDocument("duplicate")).contains(first);
    }

    /* Exercise the nested-directory and missing-entry checks through the file browser. */
    @Test
    public void browsesNestedDirectoriesAndRejectsMissingEntries() throws IOException
    {
        Fixture fixture = new Fixture();
        Path root = files
                .getRoot()
                .toPath();
        Path directory = Files.createDirectories(root.resolve("foo/bar/baz"));
        Path document = Files.writeString(directory.resolve("found.wg"), "");
        FileBrowser browser = Injector.create(FileBrowser.class);

        fixture.keys("baz", "KEY_RETURN", "KEY_^U", "missing.wg", "KEY_RETURN", " ",
                "KEY_^U", "found.wg", "KEY_RETURN");
        String filename = browser.runFromDirectory(directory
                        .getParent()
                        .toFile(),
                "Open", "File:", false, "", () -> {});
        assertThat(filename).isEqualTo(document
                .toFile()
                .getCanonicalPath());
        assertThat(fixture.writes).anySatisfy(write -> assertThat(write.text()).contains("File inaccessible"));
    }

    /* A missing file is reported and leaves the selected document intact. */
    @Test
    public void rejectsMissingDocumentSet() throws FailedActionException
    {
        Fixture fixture = new Fixture();
        DocumentSet original = fixture.processor.getDocumentSet();
        Path missing = files
                .getRoot()
                .toPath()
                .resolve("missing.wg");

        fixture.keys(" ");
        assertThatExceptionOfType(FailedActionException.class)
                .isThrownBy(() -> Action
                        .of(FileActions.LoadDocumentSetAction.class)
                        .execute(missing.toString()));
        assertThat(fixture.processor.getDocumentSet()).isSameAs(original);
        assertThat(fixture.dialogues).anySatisfy(message -> assertThat(message).startsWith("Load failed"));
    }

    /* This should remove an ordinary selection and keep a sticky selection. */
    @Test
    public void movementClearsOnlyNonStickySelections() throws FailedActionException
    {
        Fixture fixture = new Fixture();
        Document document = fixture.processor.getCurrentDocument();
        /* Non-sticky. */
        document.setParagraph(0, fixture.paragraph("foo", "bar"));
        document.setCursor(document.getCursor().withOffset(3));
        Action
                .of(ApplicationActions.SetMarkAction.class)
                .execute();
        document.setCursor(document.getCursor().withOffset(1));
        assertThat(document.isStickySelection()).isFalse();
        assertThat(document.getMark().offset()).isEqualTo(3);

        /* This should remove the selection. */
        Action
                .of(ApplicationActions.MoveWhileSelectedAction.class)
                .execute();
        assertThat(document.getMark()).isNull();

        /* Sticky. */
        document.setCursor(document.getCursor().withOffset(3));
        Action
                .of(ApplicationActions.ToggleMarkAction.class)
                .execute();
        document.setCursor(document.getCursor().withOffset(1));
        assertThat(document.isStickySelection()).isTrue();

        /* This should *not* remove the selection. */
        Action
                .of(ApplicationActions.MoveWhileSelectedAction.class)
                .execute();
        assertThat(document.getMark().paragraph()).isZero();
        assertThat(document.getMark().offset()).isEqualTo(3);

        /* Ensure that setting a mark at the beginning of a word works. */
        Action
                .of(ApplicationActions.UnsetMarkAction.class)
                .execute();
        document.setCursor(new Position(document.getCursor().paragraph(), 1, 0));
        Action
                .of(ApplicationActions.SetMarkAction.class)
                .execute();
        assertThat(document.isStickySelection()).isFalse();
        assertThat(document.getMark().word()).isEqualTo(1);
        assertThat(document.getMark().offset()).isZero();
    }

    /* Paste a three-paragraph selection into an existing paragraph without losing its raw style. */
    @Test
    public void pastesAcrossParagraphBoundaries() throws Exception
    {
        Fixture fixture = new Fixture();
        Document document = fixture.processor.getCurrentDocument();
        document.setParagraph(0, fixture.paragraph("The", "quick", "brown", "fox", "jumps"));
        document.addParagraph(fixture
                .paragraph("over", "the", "lazy")
                .withStyle("RAW"));
        document.addParagraph(fixture.paragraph("dog."));
        document.setMark(new Position(0, 0, 1));
        document.setCursor(new Position(2, document.getCursor().word(), 3));

        Action
                .of(ClipboardActions.CopyAction.class)
                .execute();
        Document fragment = Injector
                .create(DocumentClipboard.class)
                .read();
        assertThat(fragment.getParagraphs())
                .extracting(Paragraph::getStyle)
                .containsExactly("P", "RAW", "P");
        assertThat(fragment.getParagraphs()
                .getFirst()
                .getWords()).containsExactly("he", "quick", "brown", "fox", "jumps");
        assertThat(fragment.getParagraphs()
                .getLast()
                .getWords()).containsExactly("dog");

        Action
                .of(NavigationActions.GotoBeginningOfParagraphAction.class)
                .execute();
        Action
                .of(ClipboardActions.PasteAction.class)
                .execute();

        assertThat(document.getParagraphs())
                .extracting(Paragraph::getStyle)
                .containsExactly("P", "RAW", "P", "RAW", "P");
        assertThat(document.getParagraphs()
                .get(2)
                .getWords()).containsExactly("he", "quick", "brown", "fox", "jumps");
        assertThat(document.getParagraphs()
                .get(3)
                .getWords()).containsExactly("over", "the", "lazy");
        assertThat(document.getParagraphs()
                .getLast()
                .getWords()).containsExactly("dogdog.");
    }

    /* Search inside words and across paragraph boundaries, then replace the matching text. */
    @Test
    public void findsAndReplacesFragmentsAcrossParagraphs() throws FailedActionException
    {
        Fixture fixture = new Fixture();
        Document document = fixture.processor.getCurrentDocument();
        document.setParagraph(0, fixture.paragraph("WordOne", "WordTwo"));
        document.addParagraph(fixture.paragraph("WordThree"));
        FindActions.FindAction find = Action.of(FindActions.FindAction.class);
        FindActions.ReplaceThenFindAction replace = Action.of(FindActions.ReplaceThenFindAction.class);

        find.execute("WordTwo", "");
        assertThat(document.getMark().word()).isEqualTo(1);
        assertThat(document.getMark().offset()).isZero();
        assertThat(document.getCursor().offset()).isEqualTo(7);

        Action
                .of(NavigationActions.GotoBeginningOfDocumentAction.class)
                .execute();
        find.execute("One Word", "");
        assertThat(document.getMark().word()).isZero();
        assertThat(document.getMark().offset()).isEqualTo(4);
        assertThat(document.getCursor().word()).isEqualTo(1);
        assertThat(document.getCursor().offset()).isEqualTo(4);

        Action
                .of(NavigationActions.GotoBeginningOfDocumentAction.class)
                .execute();
        find.execute("Two Word", "fred");
        assertThat(document.getMark().paragraph()).isZero();
        assertThat(document.getMark().word()).isEqualTo(1);
        assertThat(document.getMark().offset()).isEqualTo(4);
        assertThat(document.getCursor().paragraph()).isEqualTo(1);
        assertThat(document.getCursor().offset()).isEqualTo(4);
        assertThatExceptionOfType(FailedActionException.class).isThrownBy(replace::execute);
        assertThat(document.getParagraphs()
                .getFirst()
                .getWords()).containsExactly("WordOne", "WordfredThree");

        Action
                .of(NavigationActions.GotoBeginningOfDocumentAction.class)
                .execute();
        find.execute("fred", " ");
        assertThatExceptionOfType(FailedActionException.class).isThrownBy(replace::execute);
        assertThat(document.getParagraphs()
                .getFirst()
                .getWords()).containsExactly("WordOne", "Word", "Three");
    }

    /* Regression test for issue #316: plain text that looks like a Markdown block
     * marker must round-trip through .md export and import unchanged. Without
     * escaping, the Markdown importer re-reads "---" as a thematic break (and the paragraph
     * vanishes entirely), "1." as an ordered-list item, and "+" as a bullet.
     */
    @Test
    public void roundTripsLiteralMarkdownBlockMarkers() throws IOException
    {
        Fixture fixture = new Fixture();
        Document document = fixture.processor.getCurrentDocument();
        document.setParagraph(0, fixture.paragraph("Chapter", "ends", "here."));
        document.addParagraph(fixture.paragraph("---"));
        document.addParagraph(fixture.paragraph("New", "scene", "begins."));
        document.addParagraph(fixture.paragraph("1.", "First", "reason"));
        document.addParagraph(fixture.paragraph("+", "plus", "bullet"));

        /* The block markers must be escaped in the exported Markdown. */
        StringWriter output = new StringWriter();
        Injector
                .create(MarkdownExporter.class)
                .exportDocument(document, output);
        String markdown = output.toString();
        assertThat(markdown).contains("\\---", "1\\.", "\\+");

        /* And re-importing the export must reproduce the original plain text, with the
         * "---" paragraph still present and the list-like lines still ordinary
         * paragraphs.
         */
        Document restored = new MarkdownImporter()
                .importDocument(new ByteArrayInputStream(markdown.getBytes(StandardCharsets.UTF_8)));
        /* The Markdown importer prepends an empty leading paragraph, so skip it in the comparison. */
        assertThat(restored.getParagraphs()).hasSize(6);
        List<Paragraph> imported = restored.getParagraphs().subList(1, 6);
        assertThat(restored.getParagraphs()
                .getFirst()
                .getWords()).containsExactly("");
        assertThat(imported)
                .extracting(Paragraph::getStyle)
                .containsExactly("P", "P", "P", "P", "P");
        assertThat(imported)
                .extracting(Paragraph::getWords)
                .containsExactlyElementsOf(document.getParagraphs()
                        .stream()
                        .map(Paragraph::getWords)
                        .toList());
    }

    /* Browse numbered headings from the Edit menu, starting at the preceding heading. */
    @Test
    public void jumpsToAHeadingFromTheTableOfContents()
    {
        Fixture fixture = new Fixture();
        Document document = fixture.processor.getCurrentDocument();
        document.setParagraph(0,
                fixture
                        .paragraph("First")
                        .withStyle("H1"));
        document.addParagraph(fixture
                .paragraph(Word.createStyleByte(Word.BOLD) + "Section")
                .withStyle("H2"));
        document.addParagraph(fixture.paragraph("Body text"));
        document.addParagraph(fixture
                .paragraph("Second")
                .withStyle("H1"));
        document.addParagraph(fixture
                .paragraph("Next", "section")
                .withStyle("H2"));
        document.setCursor(new Position(2, document.getCursor().word(), 2));

        /* Confirm the heading after the initially selected subsection. */
        fixture.keys("KEY_ESCAPE", "e", "g", "KEY_DOWN", "KEY_RETURN");
        fixture.run();
        assertThat(document.getCursor().paragraph()).isEqualTo(3);
        assertThat(document.getCursor().word()).isZero();
        assertThat(document.getCursor().offset()).isZero();
        assertThat(fixture.writes).anySatisfy(write -> assertThat(write.text()).contains("1.1. Section"));
        assertThat(fixture.writes).anySatisfy(write -> assertThat(write.text()).contains("2.1. Next section"));
    }
}
