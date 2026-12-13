/* © 2008 David Given.
 * WordGrinder is licensed under the MIT open source licence. See the COPYING
 * file in this distribution for the full text.
 */
package com.cowlark.wordgrinder.app;

import com.cowlark.wordgrinder.document.Document;
import com.cowlark.wordgrinder.document.DocumentSet;
import com.cowlark.wordgrinder.document.Paragraph;
import com.cowlark.wordgrinder.document.Position;
import com.cowlark.wordgrinder.document.Word;
import com.cowlark.wordgrinder.eventbus.EventBus;
import com.cowlark.wordgrinder.eventbus.RedrawEvent;
import com.cowlark.wordgrinder.ui.Action;
import java.util.List;

/* Share the active editor and cursor operations with navigation and typing commands. */
public abstract class AbstractEditorAction implements Action
{
    protected final WordProcessor wordProcessor;
    protected final EventBus eventBus;

    protected AbstractEditorAction(WordProcessor wordProcessor, EventBus eventBus)
    {
        this.wordProcessor = wordProcessor;
        this.eventBus = eventBus;
    }

    /**
     * Schedules a repaint for actions that only need the event bus.
     */
    public static void queueAsyncRedraw(EventBus eventBus)
    {
        eventBus.fireAsyncEvent(RedrawEvent.INSTANCE);
    }

    /**
     * Repaints synchronously for actions that only need the event bus.
     */
    public static void redrawNow(EventBus eventBus)
    {
        eventBus.fireEvent(RedrawEvent.INSTANCE);
    }

    /* Look up the paragraph and word at the current cursor. */
    protected static Paragraph paragraph(Document document)
    {
        return document.getParagraphs().get(document.getCursor().paragraph());
    }

    protected static String word(Document document)
    {
        return paragraph(document)
                .getWords()
                .get(document.getCursor().word());
    }

    /* Position the cursor after the last word of its current paragraph. */
    protected static void endOfParagraph(Document document)
    {
        int paragraph = document.getCursor().paragraph();
        List<String> words = document.getParagraphs().get(paragraph).getWords();
        int lastWord = words.size() - 1;
        document.setCursor(new Position(paragraph, lastWord, words.get(lastWord).length()));
    }

    /* Capture a mark at the start of any style controls immediately before the cursor. */
    protected static void setMark(Document document, boolean sticky)
    {
        String word = word(document);
        Position cursor = document.getCursor();
        int previous = Word.prevCharInWord(word, cursor.offset());
        document.setMark(cursor.withOffset(previous < 0 ? 0 : Word.nextCharInWord(word, previous)));
        document.setStickySelection(sticky);
    }

    /* Schedule a repaint through the editor's event bus. */
    protected final void queueAsyncRedraw()
    {
        queueAsyncRedraw(eventBus);
    }

    /* Repaint synchronously before a dialogue draws over the editor. */
    protected final void redrawNow()
    {
        redrawNow(eventBus);
    }

    /* Read the active set and selection from the editor when a command needs them. */
    protected DocumentSet getDocumentSet()
    {
        return wordProcessor.getDocumentSet();
    }

    protected Document getCurrentDocument()
    {
        return wordProcessor.getCurrentDocument();
    }

    /* Mark the set dirty when stored text changes. */
    protected void textChanged()
    {
        wordProcessor.textChanged();
    }

    /* Java word procedures take zero-based UTF-16 offsets. */
    protected boolean moveCharacter(Document document, boolean forward)
    {
        String word = word(document);
        int offset = document.getCursor().offset();
        int next = forward ? Word.nextCharInWord(word, offset) : Word.prevCharInWord(word, offset);
        if (next < 0)
            return false;

        document.setCursor(document.getCursor().withOffset(next));
        queueAsyncRedraw();
        return true;
    }

    /* Move between paragraphs, leaving the cursor unchanged at a document boundary. */
    protected boolean moveParagraph(Document document, int delta)
    {
        int next = document.getCursor().paragraph() + delta;
        queueAsyncRedraw();
        if (next < 0 || next >= document.getParagraphs().size())
            return false;

        document.setCursor(new Position(next, 0, 0));
        return true;
    }

    /* Move to the beginning of a word, optionally crossing a paragraph boundary. */
    protected boolean moveWord(Document document, boolean forward, boolean wrap)
    {
        boolean moved;
        if (forward)
        {
            Position cursor = document.getCursor();
            moved = cursor.word() + 1 < paragraph(document)
                    .getWords()
                    .size();
            if (moved)
            {
                document.setCursor(new Position(cursor.paragraph(), cursor.word() + 1, 0));
            }
            else
                document.setCursor(document.getCursor().withOffset(word(document).length()));
        }
        else
        {
            boolean insideWord = moveCharacter(document, false);
            moved = insideWord || document.getCursor().word() > 0;
            if (moved)
            {
                /* If moving back a character worked, we weren't at the beginning of the word. */
                Position cursor = document.getCursor();
                int word = insideWord ? cursor.word() : cursor.word() - 1;
                document.setCursor(new Position(cursor.paragraph(), word, 0));
            }
        }

        /* Wrap to the adjacent paragraph if movement within this one failed. */
        queueAsyncRedraw();
        if (!moved && wrap && moveParagraph(document, forward ? 1 : -1))
        {
            if (!forward)
                endOfParagraph(document);
            return true;
        }
        return moved;
    }

    /* Clear positional marks and schedule a redraw of the selection. */
    protected void unsetMark(Document document)
    {
        document.setMark(null);
        queueAsyncRedraw();
    }

    /* Match Lua's fallback from character movement to word and paragraph movement. */
    protected boolean moveCharacterAcrossWords(Document document, boolean forward)
    {
        if (moveCharacter(document, forward))
            return true;
        if (!moveWord(document, forward, true))
            return false;

        document.setCursor(document.getCursor().withOffset(forward ? 0 : word(document).length()));
        queueAsyncRedraw();
        return true;
    }
}
