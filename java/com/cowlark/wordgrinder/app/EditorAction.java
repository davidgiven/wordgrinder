/* © 2008 David Given.
 * WordGrinder is licensed under the MIT open source licence. See the COPYING
 * file in this distribution for the full text.
 */
package com.cowlark.wordgrinder.app;

import com.cowlark.wordgrinder.document.Document;
import com.cowlark.wordgrinder.document.DocumentSet;
import com.cowlark.wordgrinder.document.Paragraph;
import com.cowlark.wordgrinder.document.Word;
import com.cowlark.wordgrinder.ui.Action;

/* Share the active editor and cursor operations with navigation and typing commands. */
abstract class EditorAction implements Action
{
    protected final WordProcessor wordProcessor;

    protected EditorAction(WordProcessor wordProcessor)
    {
        this.wordProcessor = wordProcessor;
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

    /* Look up the paragraph and word at the current cursor. */
    protected static Paragraph paragraph(Document document)
    {
        return document.paragraphs.get(document.cursorParagraph);
    }

    protected static String word(Document document)
    {
        return paragraph(document)
                .words()
                .get(document.cursorWord);
    }

    /* Java word procedures take zero-based UTF-16 offsets. */
    protected boolean moveCharacter(Document document, boolean forward)
    {
        String word = word(document);
        int offset = document.cursorOffset;
        int next = forward ? Word.nextCharInWord(word, offset) : Word.prevCharInWord(word, offset);
        if (next < 0)
            return false;

        document.cursorOffset = next;
        wordProcessor.queueRedraw();
        return true;
    }

    /* Move between paragraphs, leaving the cursor unchanged at a document boundary. */
    protected boolean moveParagraph(Document document, int delta)
    {
        int next = document.cursorParagraph + delta;
        wordProcessor.queueRedraw();
        if (next < 0 || next >= document.paragraphs.size())
            return false;

        document.cursorParagraph = next;
        document.cursorWord = 0;
        document.cursorOffset = 0;
        return true;
    }

    /* Position the cursor after the last word of its current paragraph. */
    protected static void endOfParagraph(Document document)
    {
        document.cursorWord = paragraph(document)
                .words()
                .size() - 1;
        document.cursorOffset = word(document).length();
    }

    /* Move to the beginning of a word, optionally crossing a paragraph boundary. */
    protected boolean moveWord(Document document, boolean forward, boolean wrap)
    {
        boolean moved;
        if (forward)
        {
            moved = document.cursorWord + 1 < paragraph(document)
                    .words()
                    .size();
            if (moved)
            {
                document.cursorWord++;
                document.cursorOffset = 0;
            }
            else
                document.cursorOffset = word(document).length();
        }
        else
        {
            boolean insideWord = moveCharacter(document, false);
            moved = insideWord || document.cursorWord > 0;
            if (moved)
            {
                /* If moving back a character worked, we weren't at the beginning of the word. */
                if (!insideWord)
                    document.cursorWord--;
                document.cursorOffset = 0;
            }
        }

        /* Wrap to the adjacent paragraph if movement within this one failed. */
        wordProcessor.queueRedraw();
        if (!moved && wrap && moveParagraph(document, forward ? 1 : -1))
        {
            if (!forward)
                endOfParagraph(document);
            return true;
        }
        return moved;
    }

    /* Capture a mark at the start of any style controls immediately before the cursor. */
    protected static void setMark(Document document, boolean sticky)
    {
        String word = word(document);
        int previous = Word.prevCharInWord(word, document.cursorOffset);
        document.markParagraph = document.cursorParagraph;
        document.markWord = document.cursorWord;
        document.markOffset = previous < 0 ? 0 : Word.nextCharInWord(word, previous);
        document.stickySelection = sticky;
    }

    /* Clear positional marks and schedule a redraw of the selection. */
    protected void unsetMark(Document document)
    {
        document.markParagraph = -1;
        document.markWord = -1;
        document.markOffset = -1;
        wordProcessor.queueRedraw();
    }

    /* Match Lua's fallback from character movement to word and paragraph movement. */
    protected boolean moveCharacterAcrossWords(Document document, boolean forward)
    {
        if (moveCharacter(document, forward))
            return true;
        if (!moveWord(document, forward, true))
            return false;

        document.cursorOffset = forward ? 0 : word(document).length();
        wordProcessor.queueRedraw();
        return true;
    }
}
