package com.cowlark.wordgrinder.app;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertThrows;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.cowlark.wordgrinder.document.Document;
import com.cowlark.wordgrinder.document.DocumentSet;
import com.cowlark.wordgrinder.document.DocumentStyle;
import com.cowlark.wordgrinder.document.GlobalSettings;
import com.cowlark.wordgrinder.document.Paragraph;
import com.cowlark.wordgrinder.document.Word;
import com.cowlark.wordgrinder.eventbus.*;
import com.cowlark.wordgrinder.nativeinterface.Display;
import com.cowlark.wordgrinder.nativeinterface.Screen;
import com.cowlark.wordgrinder.nativeinterface.Screen.InputEvent;
import com.cowlark.wordgrinder.nativeinterface.Screen.KeyInputEvent;
import com.cowlark.wordgrinder.nativeinterface.Screen.MouseInputEvent;
import com.cowlark.wordgrinder.nativeinterface.System;
import com.cowlark.wordgrinder.ui.Ui;
import com.cowlark.wordgrinder.ui.Action;
import com.cowlark.wordgrinder.ui.Action.ActionResult;
import com.cowlark.wordgrinder.utils.Injector;
import org.junit.Test;
import org.junit.Rule;
import org.junit.rules.TemporaryFolder;
import java.io.IOException;
import java.nio.file.Files;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Queue;

public class WordProcessorTest
{
    @Rule public final TemporaryFolder files = new TemporaryFolder();

    /* Restore the selected document, styled words and Lua's UTF-8 cursor and mark offsets. */
    @Test
    public void loadsAStreamtDocumentSetFromTheMenu() throws IOException
    {
        Fixture fixture = new Fixture();
        var file = files.newFile("documents.wg").toPath();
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

        fixture.keys("KEY_ESCAPE", "l", file.toString(), "KEY_RETURN");
        fixture.run();
        assertTrue(fixture.processor.dialogues.isEmpty());
        DocumentSet set = fixture.processor.getDocumentSet();
        assertEquals(file.toString(), set.name);
        assertSame(set.documents.get(1), set.current);
        assertSame(set.current, set.documentIndex.get("Second"));
        assertEquals(List.of("First", "", "heading"), set.documents.getFirst().paragraphs.getFirst().words());
        assertEquals("H1", set.documents.getFirst().paragraphs.getFirst().style().name());
        assertEquals(3, set.current.cursorOffset);
        assertEquals(1, set.current.markOffset);
        assertEquals(Map.of("F1", "^O", "^O", "F1"), set.menu.accelerators);
        assertFalse(set.changed);
    }

    /* Reject unsupported v1 data without replacing the active set. */
    @Test
    public void rejectsVersionOneDocumentSet() throws IOException
    {
        Fixture fixture = new Fixture();
        DocumentSet previous = fixture.processor.getDocumentSet();
        var file = files.newFile("legacy.wg").toPath();
        var action = Action.of(Navigation.LoadDocumentSetAction.class);
        Files.writeString(file, "WordGrinder dumpfile v1: this is not a text file!\n");
        assertSame(ActionResult.FAILED, action.execute(file.toString()));
        assertSame(previous, fixture.processor.getDocumentSet());
        assertTrue(fixture.processor.dialogues.getLast().contains("legacy WordGrinder dump format"));
    }

    /* Install the selected document and complete the lifecycle before the deferred redraw. */
    @Test
    public void changesDocumentSetAndRefreshesEditorState()
    {
        Fixture fixture = new Fixture();
        var processor = fixture.processor;
        var previous = processor.getDocumentSet();
        var replacement = new DocumentSet();
        var selected = new Document();
        selected.name = "notes";
        selected.margin = 5;
        replacement.documents.add(selected);
        replacement.current = selected;
        fixture.settings.lookandfeel.denseparagraphs = true;
        processor.charStyle().setCurrentStyleHint(Word.BOLD, Word.STYLE_ALL);

        /* Observe the new set during registration and the prepared layout during load notification. */
        List<String> events = new ArrayList<>();
        fixture.bus.addEventListener(RegisterAddonsEvent.class, event -> {
            assertSame(replacement, processor.getDocumentSet());
            assertSame(selected, processor.getCurrentDocument());
            events.add("register");
        });
        fixture.bus.addEventListener(DocumentLoadedEvent.class, event -> {
            assertEquals(66, selected.wrapWidth);
            assertEquals(4, selected.paragraphs.getFirst().getIndentOfLine(0));
            events.add("loaded");
        });
        fixture.bus.addEventListener(RedrawEvent.class, event -> events.add("redraw"));

        processor.changeDocumentSet(replacement);
        assertSame(selected, replacement.documentIndex.get("notes"));
        assertEquals(1, selected.wordCount);
        assertEquals(0, processor.charStyle().getCurrentStyleHint());
        assertFalse(replacement.changed);
        assertSame(previous.documents.getFirst(), previous.current);
        assertEquals(List.of("register", "loaded"), events);
        fixture.bus.flushAsyncEvents();
        assertEquals(List.of("register", "loaded", "redraw"), events);
    }

    /* Open the About box from the current menu and dismiss it with Space. */
    @Test
    public void opensAboutFromTheMenu()
    {
        Fixture fixture = new Fixture();
        fixture.keys("KEY_ESCAPE", "a", " ");
        fixture.run();
        var text = fixture.writes.stream().map(ScreenWrite::text).toList();
        assertTrue(text.contains("About WordGrinder"));
        assertTrue(text.stream().anyMatch(line -> line.startsWith("WordGrinder ")));
        assertTrue(text.contains("(c) 2007-2022 David Given"));
        assertTrue(text.stream().anyMatch(line -> line.startsWith("File format version ")));
        assertTrue(text.contains("<press SPACE to continue>"));
    }

    /* The second half of a heading begins in its configured next style. */
    @Test
    public void splitsParagraphIntoItsNextStyle()
    {
        Fixture fixture = new Fixture();
        var styles = fixture.processor.getDocumentStyles();
        Document document = fixture.processor.getCurrentDocument();
        document.paragraphs.set(0, fixture.paragraph("heading", "body").withStyle(styles.get("H1")));
        document.cursorWord = 1;

        assertSame(ActionResult.SUCCEEDED, Action.of(Navigation.SplitCurrentParagraphAction.class).execute());
        assertEquals(List.of("heading"), document.paragraphs.getFirst().words());
        assertSame(styles.get("H1"), document.paragraphs.getFirst().style());
        assertEquals(List.of("body"), document.paragraphs.getLast().words());
        assertSame(styles.get("P"), document.paragraphs.getLast().style());
        assertEquals(1, document.cursorParagraph);
        assertEquals(0, document.cursorWord);
        assertEquals(0, document.cursorOffset);
    }

    /* A backward selection includes both endpoint paragraphs in a style change. */
    @Test
    public void changesStylesAcrossASelection()
    {
        Fixture fixture = new Fixture();
        Document document = fixture.processor.getCurrentDocument();
        document.paragraphs.set(0, fixture.paragraph("first"));
        document.paragraphs.add(fixture.paragraph("second"));
        document.paragraphs.add(fixture.paragraph("third"));
        document.markParagraph = 1;
        document.markWord = 0;
        document.markOffset = 0;
        var action = Action.of(Navigation.ChangeParagraphStyleAction.class);

        assertSame(ActionResult.FAILED, action.execute("missing"));
        assertTrue(fixture.processor.dialogues.getFirst().startsWith("Unknown paragraph style"));
        assertEquals(1, document.markParagraph);
        assertSame(ActionResult.SUCCEEDED, action.execute("LN"));
        assertEquals(List.of("LN", "LN", "P"),
                document.paragraphs.stream().map(paragraph -> paragraph.style().name()).toList());
        assertEquals(1, document.paragraphs.get(0).number);
        assertEquals(2, document.paragraphs.get(1).number);
        assertEquals(-1, document.markParagraph);
    }

    /* Keep the Lua style order and apply dense layout to existing plain text. */
    @Test
    public void updatesDocumentStylesFromLookAndFeel()
    {
        Fixture fixture = new Fixture();
        var processor = fixture.processor;
        var styles = processor.getDocumentStyles();
        assertEquals(List.of("P", "H1", "H2", "H3", "H4", "Q", "LB", "LN", "L", "V", "PRE", "RAW"),
                List.copyOf(styles.keySet()));
        assertEquals("P", styles.get("H1").nextStyle());
        assertEquals("-", styles.get("LB").bullet());
        assertTrue(styles.get("LN").numbered());

        /* Change the layout setting and verify that the already open document uses it. */
        var document = processor.getCurrentDocument();
        assertEquals(1, document.spaceAbove(0));
        fixture.settings.lookandfeel.denseparagraphs = true;
        processor.updateDocumentStyles();
        var paragraph = document.paragraphs.getFirst();
        assertEquals(processor.getDocumentStyles().get("P"), paragraph.style());
        assertEquals(List.of(""), paragraph.words());
        assertEquals(0, document.spaceAbove(0));
        assertEquals(0, document.spaceBelow(0));
        assertEquals(4, paragraph.getIndentOfLine(0));
    }

    /* Whitespace separates inserted words while the surrounding text stays in place. */
    @Test
    public void insertsWhitespaceSeparatedTextIntoAParagraph()
    {
        Fixture fixture = new Fixture();
        Document document = fixture.processor.getCurrentDocument();
        document.paragraphs.set(0, fixture.paragraph("ab"));
        document.cursorOffset = 1;
        var insert = Action.of(Navigation.InsertStringIntoParagraphAction.class);

        assertSame(ActionResult.SUCCEEDED, insert.execute(" \t\n"));
        assertFalse(fixture.processor.getDocumentSet().changed);
        assertSame(ActionResult.SUCCEEDED, insert.execute(" \tfirst\n second  "));
        assertEquals(List.of("afirst", "secondb"), document.paragraphs.getFirst().words());
        assertEquals(1, document.cursorWord);
        assertEquals(6, document.cursorOffset);
    }

    /* Both delete directions consume the selection before falling back to character deletion. */
    @Test
    public void deletesSelectionBeforeDeletingACharacterInEitherDirection()
    {
        Fixture fixture = new Fixture();
        Document document = fixture.processor.getCurrentDocument();
        var previous = Action.of(Navigation.DeleteSelectionOrPreviousCharAction.class);
        var next = Action.of(Navigation.DeleteSelectionOrNextCharAction.class);
        document.paragraphs.set(0, fixture.paragraph("abc"));
        document.markParagraph = 0;
        document.markWord = 0;
        document.markOffset = 1;
        document.cursorOffset = 2;

        assertSame(ActionResult.SUCCEEDED, previous.execute());
        assertEquals(List.of("ac"), document.paragraphs.getFirst().words());
        assertSame(ActionResult.SUCCEEDED, previous.execute());
        assertEquals(List.of("c"), document.paragraphs.getFirst().words());

        document.paragraphs.set(0, fixture.paragraph("abc"));
        document.markParagraph = 0;
        document.markWord = 0;
        document.markOffset = 2;
        document.cursorOffset = 1;
        assertSame(ActionResult.SUCCEEDED, next.execute());
        assertEquals(List.of("ac"), document.paragraphs.getFirst().words());
        assertSame(ActionResult.SUCCEEDED, next.execute());
        assertEquals(List.of("a"), document.paragraphs.getFirst().words());
    }

    /* Delete a backward selection across paragraphs while preserving the surviving styles. */
    @Test
    public void deletesAcrossParagraphs()
    {
        Fixture fixture = new Fixture();
        Document document = fixture.processor.getCurrentDocument();
        String bold = Word.createStyleByte(Word.BOLD);
        String italic = Word.createStyleByte(Word.ITALIC);
        document.paragraphs.set(0, fixture.paragraph(bold + "abc", "discard"));
        document.paragraphs.add(fixture.paragraph("discard"));
        document.paragraphs.add(fixture.paragraph(italic + "xyz", "tail"));
        document.cursorOffset = 2;
        document.markParagraph = 2;
        document.markWord = 0;
        document.markOffset = 3;

        var action = Action.of(Navigation.DeleteAction.class);
        assertSame(ActionResult.SUCCEEDED, action.execute());
        assertEquals(1, document.paragraphs.size());
        assertEquals(List.of(bold + "a" + italic + "z", "tail"), document.paragraphs.getFirst().words());
        assertEquals(0, document.cursorParagraph);
        assertEquals(0, document.cursorWord);
        assertEquals(2, document.cursorOffset);
        assertEquals(-1, document.markParagraph);
        assertEquals(2, document.wordCount);
        assertTrue(fixture.processor.getDocumentSet().changed);
        assertSame(ActionResult.FAILED, action.execute());
    }

    /* Typing replaces an ordinary selection and preserves the preceding word boundary. */
    @Test
    public void typingReplacesOnlyNonStickySelections()
    {
        Fixture fixture = new Fixture();
        Document document = fixture.processor.getCurrentDocument();
        document.paragraphs.set(0, fixture.paragraph("one", "discard", "three"));
        document.markParagraph = 0;
        document.markWord = 1;
        document.markOffset = 0;
        document.cursorWord = 2;
        document.cursorOffset = 2;

        /* A sticky selection remains intact when the typing action runs. */
        document.stickySelection = true;
        assertSame(ActionResult.SUCCEEDED, Action.of(Navigation.TypeWhileSelectedAction.class).execute());
        assertEquals(List.of("one", "discard", "three"), document.paragraphs.getFirst().words());
        assertEquals(0, document.markParagraph);

        /* The input loop deletes the ordinary selection before inserting the typed character. */
        document.stickySelection = false;
        fixture.keys("X");
        fixture.run();
        assertEquals(List.of("one", "Xree"), document.paragraphs.getFirst().words());
        assertEquals(1, document.cursorWord);
        assertEquals(1, document.cursorOffset);
        assertEquals(-1, document.markParagraph);
    }

    /* Splitting preserves the typing hint and the styles of the text on either side. */
    @Test
    public void splitsAndInsertsWithTheCurrentTypingStyle()
    {
        Fixture fixture = new Fixture();
        Document document = fixture.processor.getCurrentDocument();
        String italic = Word.createStyleByte(Word.ITALIC);
        String bold = Word.createStyleByte(Word.BOLD);
        String normal = Word.createStyleByte(0);
        document.paragraphs.set(0, fixture.paragraph("a" + italic + "bc", "tail"));
        document.cursorOffset = 1;
        fixture.processor.queueRedraw();
        Action.of(Navigation.SetStyleAction.class).execute("b");

        /* Set the cursor between the style markers before the original right-hand text. */
        assertSame(ActionResult.SUCCEEDED, Action.of(Navigation.SplitCurrentWordAction.class).execute());
        assertEquals(List.of("a", bold + normal + italic + "bc", "tail"),
                document.paragraphs.getFirst().words());
        assertEquals(1, document.cursorWord);
        assertEquals(1, document.cursorOffset);
        assertEquals(Word.BOLD, fixture.processor.charStyle().getCurrentStyleHint());

        /* Insertion replaces the temporary markers while keeping the original text italic. */
        assertSame(ActionResult.SUCCEEDED, Action.of(Navigation.InsertStringIntoWordAction.class).execute("😀"));
        assertEquals(List.of("a", bold + "😀" + italic + "bc", "tail"),
                document.paragraphs.getFirst().words());
        assertEquals(3, document.cursorOffset);
        assertEquals(3, document.wordCount);
        assertTrue(fixture.processor.getDocumentSet().changed);
    }

    /* Keep typing overrides until the cursor moves and report the result in the status bar. */
    @Test
    public void tracksTypingStyleThroughMovesAndOverrides()
    {
        Fixture fixture = new Fixture();
        Document document = fixture.processor.getCurrentDocument();
        document.paragraphs.set(0, fixture.paragraph(
                Word.createStyleByte(Word.BOLD) + "first" + Word.createStyleByte(0), "next"));
        var setStyle = Action.of(Navigation.SetStyleAction.class);

        /* Moving to the start of the next word uses the style on the left. */
        document.cursorWord = 1;
        fixture.processor.queueRedraw();
        assertEquals(Word.BOLD, fixture.processor.charStyle().getCurrentStyleHint());

        /* An ordinary redraw leaves the manual override in place. */
        assertSame(ActionResult.SUCCEEDED, setStyle.execute("i"));
        fixture.processor.queueRedraw();
        var statusBar = new BuildStatusBarEvent();
        fixture.bus.fireEvent(statusBar);
        assertEquals(List.of(new BuildStatusBarEvent.Field(110, "IB.")), statusBar.fields);

        /* Another cursor move replaces the override with the document style. */
        document.cursorOffset = 1;
        fixture.processor.queueRedraw();
        assertEquals(0, fixture.processor.charStyle().getCurrentStyleHint());
        setStyle.execute("u");
        assertEquals(Word.UNDERLINE, fixture.processor.charStyle().getCurrentStyleHint());
        setStyle.execute("o");
        assertEquals(0, fixture.processor.charStyle().getCurrentStyleHint());
    }

    /* Move through wrapped lines and use the actual screen row and page positions. */
    @Test
    public void navigatesWrappedLinesAndDisplayedPageBoundaries()
    {
        Fixture fixture = new Fixture();
        Document document = fixture.processor.getCurrentDocument();
        document.paragraphs = List.of(fixture.paragraph("aa", "bb", "cc", "dd"));
        fixture.settings.lookandfeel.enabled = true;
        fixture.settings.lookandfeel.maxwidth = 8;
        document.cursorWord = 1;
        document.cursorOffset = 1;
        Action.of(RedrawScreenAction.class).execute();

        /* Preserve the visual column while moving down to the second line and back. */
        Action.of(Navigation.GotoNextLineAction.class).execute();
        assertEquals(3, document.cursorWord);
        assertEquals(1, document.cursorOffset);
        Action.of(Navigation.GotoPreviousLineAction.class).execute();
        assertEquals(1, document.cursorWord);
        assertEquals(1, document.cursorOffset);

        /* Move through page boundaries and locate a word by its drawn screen coordinates. */
        Action.of(Navigation.GotoNextPageAction.class).execute();
        assertEquals(3, document.cursorWord);
        Action.of(Navigation.GotoPreviousPageAction.class).execute();
        assertEquals(1, document.cursorWord);
        Action.of(Navigation.GotoXYPositionAction.class).execute(38, 12);
        assertEquals(2, document.cursorWord);
        assertEquals(1, document.cursorOffset);
        Action.of(Navigation.GotoEndOfLineAction.class).execute();
        assertEquals(3, document.cursorWord);
        assertEquals(2, document.cursorOffset);
        Action.of(Navigation.GotoBeginningOfLineAction.class).execute();
        assertEquals(2, document.cursorWord);
        assertEquals(0, document.cursorOffset);
    }

    /* Switching documents refreshes their layout and word count. */
    @Test
    public void switchesToAnIndexedDocument()
    {
        Fixture fixture = new Fixture();
        var set = fixture.processor.getDocumentSet();
        Document next = new Document();
        next.name = "notes";
        next.margin = 8;
        next.paragraphs.set(0, fixture.paragraph("one", "two"));
        set.documents.add(next);
        set.documentIndex.put(next.name, next);

        var action = Action.of(Navigation.ChangeDocumentAction.class);
        assertSame(ActionResult.SUCCEEDED, action.execute("notes"));
        assertSame(next, set.current);
        assertEquals(2, next.wordCount);
        assertEquals(60, next.wrapWidth);
        assertSame(ActionResult.FAILED, action.execute("absent"));
        assertSame(next, set.current);
    }

    /* Draw the document around its scroll anchor and retain the visible row positions. */
    @Test
    public void redrawPlacesCursorAndMarksAcrossParagraphs()
    {
        Fixture fixture = new Fixture();
        Document document = fixture.processor.getCurrentDocument();
        document.paragraphs = List.of(fixture.paragraph("ab"), fixture.paragraph("cd"));
        fixture.settings.lookandfeel.scrollmode = "Jump";
        fixture.settings.lookandfeel.terminators = true;
        document.redrawParagraph = 0;
        document.redrawWord = 0;
        document.markParagraph = 0;
        document.markWord = 0;
        document.markOffset = 1;
        document.cursorParagraph = 1;
        document.cursorOffset = 1;

        /* Keep the anchor while the cursor is visible, and draw the selection between them. */
        Action.of(RedrawScreenAction.class).execute();
        assertEquals(0, document.redrawParagraph);
        assertEquals(new ScreenWrite(2, 12, ""), fixture.cursor);
        assertEquals(new RedrawScreenAction.LinePosition(0, 0, 1), fixture.processor.getPositionOfLine(11));
        assertEquals(new RedrawScreenAction.LinePosition(1, 0, 1), fixture.processor.getPositionOfLine(12));
        assertEquals(0, document.topParagraph);
        assertEquals(1, document.bottomParagraph);
        assertEquals(List.of(new ScreenWrite(2, 11, "b"), new ScreenWrite(1, 12, "c")), fixture.reversedGlyphs);
        assertTrue(fixture.writes.contains(new ScreenWrite(1, 10, "-".repeat(78))));
        assertTrue(fixture.writes.contains(new ScreenWrite(1, 13, "-".repeat(78))));

        /* Use the Unicode variants when the screen supports them. */
        fixture.unicode = true;
        fixture.writes.clear();
        Action.of(RedrawScreenAction.class).execute();
        assertTrue(fixture.writes.contains(new ScreenWrite(0, 8, "₀")));
        assertTrue(fixture.writes.contains(new ScreenWrite(1, 10, "▔".repeat(78))));
        assertTrue(fixture.writes.contains(new ScreenWrite(1, 13, "▁".repeat(78))));
    }

    /* Render ordered add-on fields and reserve the bottom row only when the bar is shown. */
    @Test
    public void redrawBuildsStatusBarAndPositionsMessagesAboveIt()
    {
        Fixture fixture = new Fixture();
        var set = fixture.processor.getDocumentSet();
        set.name = "drafts\\novel.wg";
        set.changed = true;

        /* Supply fields in reverse priority order to exercise the synchronous build event. */
        int[] builds = {0};
        fixture.bus.addEventListener(BuildStatusBarEvent.class, event -> {
            builds[0]++;
            event.fields.add(new BuildStatusBarEvent.Field(200, "Words: 5"));
            event.fields.add(new BuildStatusBarEvent.Field(100, "P: 1/1"));
        });
        fixture.processor.nonmodalMessage("Saved");
        var redraw = Action.of(RedrawScreenAction.class);
        redraw.execute();

        /* Check the two alignments and the message row below the document. */
        String details = "  │ P: 1/1 │ ... │ Words: 5";
        assertEquals(List.of(new ScreenWrite(0, 23, "novel.wg[main] CHANGED"),
                new ScreenWrite(80 - details.length(), 23, details),
                new ScreenWrite(0, 22, "Saved")), fixture.writes);
        assertEquals(1, builds[0]);

        /* Hiding the status bar frees its row and skips field collection. */
        set.statusBar = false;
        fixture.writes.clear();
        redraw.execute();
        assertEquals(List.of(new ScreenWrite(0, 23, "Saved")), fixture.writes);
        assertEquals(1, builds[0]);
    }

    /* New editors can navigate immediately with the cursor on a blank word. */
    @Test
    public void startsWithOneSelectedDocumentAndOneBlankParagraph()
    {
        Fixture fixture = new Fixture();
        var set = fixture.processor.getDocumentSet();
        Document current = fixture.processor.getCurrentDocument();

        /* Use the same document for the selection, list and name index. */
        assertEquals(List.of(current), set.documents);
        assertSame(current, set.documentIndex.get("main"));
        assertEquals(1, current.paragraphs.size());
        assertEquals(List.of(""), current.paragraphs.getFirst().words());
        assertSame(ActionResult.SUCCEEDED, new Navigation.GotoEndOfDocumentAction(fixture.processor).execute());
        assertEquals(0, current.cursorOffset);
    }

    /* A selection starting at index zero is distinct from an unset mark. */
    @Test
    public void setsAndClearsMarkAtDocumentStart()
    {
        Fixture fixture = new Fixture();
        Document document = fixture.processor.getCurrentDocument();
        assertEquals(-1, document.markParagraph);
        assertSame(ActionResult.SUCCEEDED, new Navigation.SetMarkAction(fixture.processor).execute());
        assertEquals(0, document.markParagraph);
        assertEquals(0, document.markWord);
        assertEquals(0, document.markOffset);
        assertSame(ActionResult.SUCCEEDED, new Navigation.UnsetMarkAction(fixture.processor).execute());
        assertEquals(-1, document.markParagraph);
        assertEquals(-1, document.markWord);
        assertEquals(-1, document.markOffset);
    }

    /* Preserve zero-based offsets while moving over supplementary Unicode characters. */
    @Test
    public void navigationMovesOverCodePointsAndAcrossParagraphs()
    {
        Fixture fixture = new Fixture();
        Document document = fixture.processor.getCurrentDocument();
        document.paragraphs.set(0, fixture.paragraph("first", "😀z"));
        document.paragraphs.add(fixture.paragraph("last"));
        document.cursorWord = 1;

        /* Moving back within the second word must stay in that word. */
        assertSame(ActionResult.SUCCEEDED, new Navigation.GotoNextCharAction(fixture.processor).execute());
        assertEquals(2, document.cursorOffset);
        assertSame(ActionResult.SUCCEEDED, new Navigation.GotoPreviousWordAction(fixture.processor).execute());
        assertEquals(1, document.cursorWord);
        assertEquals(0, document.cursorOffset);

        /* A wrapped character move at the end of the word enters the next paragraph. */
        new Navigation.GotoEndOfWordAction(fixture.processor).execute();
        assertSame(ActionResult.SUCCEEDED, new Navigation.GotoNextCharWAction(fixture.processor).execute());
        assertEquals(1, document.cursorParagraph);
        assertEquals(0, document.cursorWord);
        assertEquals(0, document.cursorOffset);
        assertSame(ActionResult.FAILED, new Navigation.GotoNextParagraphAction(fixture.processor).execute());
    }

    /* Join styled text across a paragraph boundary and mark the document set dirty. */
    @Test
    public void navigationDeletesAcrossParagraphBoundaries()
    {
        Fixture fixture = new Fixture();
        Document document = fixture.processor.getCurrentDocument();
        String bold = Word.createStyleByte(Word.BOLD);
        document.paragraphs.set(0, fixture.paragraph(bold + "first"));
        document.paragraphs.add(fixture.paragraph("second", "third"));
        document.cursorOffset = bold.length() + "first".length();

        /* Delete at the word end to merge it with the first word of the next paragraph. */
        assertSame(ActionResult.SUCCEEDED, new Navigation.DeleteNextCharAction(fixture.processor).execute());
        assertEquals(1, document.paragraphs.size());
        assertEquals(List.of(bold + "first" + Word.createStyleByte(0) + "second", "third"),
                document.paragraphs.getFirst().words());
        assertEquals(bold.length() + "first".length(), document.cursorOffset);
        assertTrue(fixture.processor.getDocumentSet().changed);
        assertTrue(fixture.processor.getDocumentSet().justChanged);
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
                    assertEquals(1, fixture.redraws);
                });
        fixture.bus.addEventListener(
                KeyTypedEvent.class, event -> {
                    assertEquals(1, fixture.redraws);
                    events.add(event.value);
                    event.value = "replacement";
                });
        fixture.bus.fireAsyncEvent(new ChangedEvent());
        fixture.idling = true;
        fixture.keys("x");
        fixture.run();
        assertEquals(List.of("changed", "waiting", "idle", "x", "waiting"), events);
        assertEquals(List.of("replacement"), fixture.processor.getCurrentDocument().paragraphs.getFirst().words());
        assertEquals(2, fixture.redraws);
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
        assertTrue(typed.isEmpty());
        var document = fixture.processor.getCurrentDocument();
        assertEquals(2, document.paragraphs.size());
        assertEquals(List.of("", ""), document.paragraphs.getFirst().words());
        assertEquals(List.of(Word.createStyleByte(0)), document.paragraphs.getLast().words());
        assertEquals(1, document.cursorParagraph);
        assertTrue(fixture.processor.dialogues.isEmpty());
        assertEquals(7, fixture.redraws);
    }

    /* Check default, centred and visible document margins on an 80-column screen. */
    @Test
    public void resizeSetsDocumentWrapWidth()
    {
        Fixture fixture = new Fixture();
        var resize = Action.of(WordProcessor.ResizeScreenAction.class);
        var document = fixture.processor.getCurrentDocument();
        resize.execute();
        assertEquals(80, document.wrapWidth);

        /* Centre the paper, rounding the margin down for an odd maximum width. */
        fixture.settings.lookandfeel.enabled = true;
        fixture.settings.lookandfeel.maxwidth = 61;
        resize.execute();
        assertEquals(62, document.wrapWidth);

        /* A visible document margin gets two extra columns on each side. */
        document.margin = 12;
        resize.execute();
        assertEquals(52, document.wrapWidth);
    }

    /* Verify that the injected quit action requests a successful process exit. */
    @Test
    public void terminateProgramRequestsSuccessfulExit()
    {
        Fixture fixture = new Fixture();
        Action.of(WordProcessor.TerminateProgramAction.class).execute();
        assertEquals(List.of(0), fixture.exitStatuses);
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
                        assertEquals(redraws + 1, fixture.redraws);
                    }
                });
        fixture.keys("KEY_UNKNOWN", "KEY_RESIZE", "x", "KEY_REDRAW");
        fixture.run();
        assertEquals(
                List.of(
                        "Welcome to WordGrinder! Press ESC to show the menu.",
                        "UNKNOWN is not bound --- try ESCAPE for a menu",
                        "UNKNOWN is not bound --- try ESCAPE for a menu",
                        "UNKNOWN is not bound --- try ESCAPE for a menu"), fixture.messageWrites());
        assertEquals(6, fixture.redraws);
    }

    /* Multiple queued messages appear newest first from the bottom upwards. */
    @Test
    public void messagesQueueOneRedrawAndStackAboveTheWelcomeMessage()
    {
        Fixture fixture = new Fixture();
        fixture.processor.nonmodalMessage("first");
        fixture.processor.nonmodalMessage("second");
        fixture.run();
        assertEquals(
                List.of("Welcome to WordGrinder! Press ESC to show the menu.", "second", "first"),
                fixture.messageWrites());
        assertEquals(1, fixture.redraws);
    }

    /* Mouse events bypass text dispatch, and system quit requests are cancelled after input. */
    @Test
    public void handlesMouseAndCancelsQuitRequests()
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
        var gotoPosition = mock(Navigation.GotoXYPositionAction.class);
        when(gotoPosition.execute(anyInt(), anyInt())).thenAnswer(invocation -> {
            positions.add(invocation.getArgument(0) + "," + invocation.getArgument(1));
            return ActionResult.SUCCEEDED;
        });
        Injector.bindInstance(Navigation.GotoXYPositionAction.class, gotoPosition);
        try
        {
            fixture.run();
        }
        finally
        {
            Injector.removeBindingForTesting(Navigation.GotoXYPositionAction.class);
        }

        /* Press and drag move the cursor, and printable input still reaches the event bus. */
        assertEquals(List.of("2,3", "4,5"), positions);
        assertEquals(List.of("z"), typed);
        assertFalse(fixture.ui.isQuitting());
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
        fixture.keys("a", "b");
        fixture.run();
        assertEquals(List.of("b"), typed);
        assertEquals(1, fixture.processor.dialogues.size());
        assertTrue(fixture.processor.dialogues
                .get(0)
                .startsWith("Internal error!\nSomething went wrong"));
        assertTrue(fixture.processor.dialogues
                .get(0)
                .contains("IllegalStateException: test failure"));
        assertEquals(3, fixture.redraws);
    }

    /* An Error terminates the intentionally endless loop without entering its recovery handler. */
    private static final class Stop extends Error
    {
    }

    private static class RecordingProcessor extends WordProcessor
    {
        /* Record recovery dialogues and share the production redraw event path. */
        final List<String> dialogues = new ArrayList<>();
        private final EventBus bus;

        /* Register the recording subclass under the type used by injected actions. */
        RecordingProcessor(Ui ui, Screen screen, EventBus bus, GlobalSettings settings)
        {
            /* Navigation is unused by the input-loop scenarios in this fixture. */
            super(ui, screen, bus, null, settings);
            this.bus = bus;

            /* Let actions resolve this fixture's editor. */
            Injector.bindInstance(WordProcessor.class, this);
        }

        @Override
        protected void modalMessage(String title, String text)
        {
            dialogues.add(title + "\n" + text);
            bus.fireEvent(RedrawEvent.INSTANCE);
        }
    }

    /* Retain cell coordinates so tests can distinguish the message and status rows. */
    private record ScreenWrite(int x, int y, String text)
    {
    }

    /* Script input independently of cursor blink periods; idle listeners end simulated timeouts. */
    private static class Fixture
    {
        final Queue<InputEvent> input = new ArrayDeque<>();
        final List<ScreenWrite> writes = new ArrayList<>();
        final List<ScreenWrite> reversedGlyphs = new ArrayList<>();
        ScreenWrite cursor;
        int attributes;
        final EventBus bus = new EventBus();
        int redraws;
        boolean idling;
        boolean unicode;
        final Screen screen = createScreen();
        final Ui ui = new Ui(screen);
        final Display display = createDisplay();
        final List<Integer> exitStatuses = new ArrayList<>();
        final GlobalSettings settings = new GlobalSettings();
        final RecordingProcessor processor = createProcessor();

        /* Provide screen metrics and capture the editor's visible output. */
        private Screen createScreen()
        {
            Screen backend = mock(Screen.class, invocation -> {
                if (invocation.getMethod().getReturnType() != void.class)
                    throw new AssertionError("Unexpected screen call: " + invocation.getMethod().getName());
                return null;
            });
            doReturn(new int[]{80, 24}).when(backend).getScreenSize();
            doAnswer(invocation -> unicode).when(backend).useUnicode();
            doAnswer(invocation -> invocation.<String>getArgument(0).length())
                    .when(backend).getStringWidth(anyString());
            doAnswer(invocation -> {
                String value = invocation.getArgument(0);
                int width = invocation.getArgument(1);
                return value.substring(0, Math.min(value.length(), width));
            }).when(backend).getBoundedString(anyString(), anyInt());

            /* Keep track of text, cursor movement and completed screen clears. */
            doAnswer(invocation -> {
                cursor = new ScreenWrite(invocation.getArgument(0), invocation.getArgument(1), "");
                return null;
            }).when(backend).gotoXY(anyInt(), anyInt());
            doAnswer(invocation -> {
                writes.add(new ScreenWrite(invocation.getArgument(0), invocation.getArgument(1),
                        invocation.getArgument(2)));
                return null;
            }).when(backend).write(anyInt(), anyInt(), anyString());
            doAnswer(invocation -> {
                redraws++;
                return null;
            }).when(backend).clearScreen();

            /* Deliver queued input or simulate an idle timeout. */
            doAnswer(invocation -> nextEvent()).when(backend).getEvent();
            doAnswer(invocation -> nextEvent()).when(backend).getEvent(anyDouble());
            return backend;
        }

        /* Stop the editor loop once the fixture has consumed all its input. */
        private InputEvent nextEvent()
        {
            if (idling)
                return new KeyInputEvent("KEY_TIMEOUT");
            if (input.isEmpty())
                throw new Stop();
            return input.remove();
        }

        /* Capture glyphs drawn under the reverse-video attribute. */
        private Display createDisplay()
        {
            Display backend = mock(Display.class, invocation -> {
                throw new AssertionError("Unexpected display call: " + invocation.getMethod().getName());
            });
            doAnswer(invocation -> {
                attributes = (attributes & invocation.<Integer>getArgument(0))
                        | invocation.<Integer>getArgument(1);
                return null;
            }).when(backend).dpy_setattr(anyInt(), anyInt());
            doAnswer(invocation -> {
                if ((attributes & Word.REVERSE) != 0)
                    reversedGlyphs.add(new ScreenWrite(invocation.getArgument(0), invocation.getArgument(1),
                            Character.toString(invocation.<Integer>getArgument(2))));
                return null;
            }).when(backend).dpy_writechar(anyInt(), anyInt(), anyInt());
            doReturn(1).when(backend).getCharacterWidth(anyInt());
            return backend;
        }

        /* Register the screen and renderer before the editor builds its initial paragraph. */
        private RecordingProcessor createProcessor()
        {
            Injector.resetForTesting();
            Injector.bindInstance(Screen.class, screen);
            Injector.bindInstance(Ui.class, ui);
            Injector.bindInstance(Word.class, new Word(display));
            Injector.bindInstance(EventBus.class, bus);
            settings.lookandfeel.terminators = false;
            Injector.bindInstance(GlobalSettings.class, settings);

            /* Record exit requests without terminating the test process. */
            System system = mock(System.class, invocation -> {
                throw new AssertionError("Unexpected system call: " + invocation.getMethod().getName());
            });
            doAnswer(invocation -> {
                exitStatuses.add(invocation.getArgument(0));
                return null;
            }).when(system).exit(anyInt());
            Injector.bindInstance(System.class, system);
            return new RecordingProcessor(ui, screen, bus, settings);
        }

        /* Message-only assertions exclude the visible status bar's bottom row. */
        List<String> messageWrites()
        {
            return writes.stream().filter(write -> write.y() < 23).map(ScreenWrite::text).toList();
        }

        /* Build model paragraphs with the same rendering environment as the editor. */
        Paragraph paragraph(String... words)
        {
            return Paragraph.builder()
                    .setDocumentStyle(DocumentStyle.builder("Paragraph", "P").build())
                    .setWords(words)
                    .build();
        }

        void keys(String... keys)
        {
            for (String key : keys)
                input.add(new KeyInputEvent(key));
        }

        void run()
        {
            assertThrows(Stop.class, processor::run);
        }
    }
}
