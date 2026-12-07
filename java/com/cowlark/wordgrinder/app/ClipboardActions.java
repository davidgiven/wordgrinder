/* © 2008 David Given.
 * WordGrinder is licensed under the MIT open source licence. See the COPYING
 * file in this distribution for the full text.
 */
package com.cowlark.wordgrinder.app;

import com.cowlark.wordgrinder.app.TypingActions.DeleteAction;
import com.cowlark.wordgrinder.document.Document;
import com.cowlark.wordgrinder.document.Paragraph;
import com.cowlark.wordgrinder.document.Position;
import com.cowlark.wordgrinder.document.Word;
import com.cowlark.wordgrinder.eventbus.EventBus;
import com.cowlark.wordgrinder.fileio.DocumentClipboard;
import com.cowlark.wordgrinder.ui.Command;
import com.cowlark.wordgrinder.ui.FailedActionException;
import com.cowlark.wordgrinder.ui.VoidAction;
import com.cowlark.wordgrinder.utils.Injector.Inject;
import java.io.IOException;
import java.util.ArrayList;

/**
 * Commands that copy or transfer document text through the clipboard.
 */
public final class ClipboardActions
{
    /* Represent Cmd.Copy from navigate.lua. */
    public static class CopyAction extends AbstractEditorAction implements VoidAction
    {
        private final DocumentClipboard clipboard;

        @Inject
        public CopyAction(WordProcessor wordProcessor, EventBus eventBus, DocumentClipboard clipboard)
        {
            super(wordProcessor, eventBus);
            this.clipboard = clipboard;
        }

        @Override
        @Command
        public void execute() throws FailedActionException
        {
            execute(false);
        }

        @Command
        public void execute(boolean keepSelection) throws FailedActionException
        {
            Document document = getCurrentDocument();
            if (document.markParagraph < 0)
                throw new FailedActionException();

            /* Order the selection and copy all the paragraphs from the selected area. */
            Position mark = new Position(document.markParagraph, document.markWord, document.markOffset);
            Position cursor = new Position(document.cursorParagraph, document.cursorWord, document.cursorOffset);
            boolean markFirst = mark.compareTo(cursor) <= 0;
            Position start = markFirst ? mark : cursor;
            Position end = markFirst ? cursor : mark;
            Document buffer = new Document();
            buffer.paragraphs.clear();
            for (int index = start.paragraph(); index <= end.paragraph(); index++)
            {
                Paragraph paragraph = document.paragraphs.get(index);
                int first = index == start.paragraph() ? start.word() : 0;
                int last = index == end.paragraph() ? end.word() : paragraph
                        .words()
                        .size() - 1;
                ArrayList<String> words = new ArrayList<>(paragraph
                        .words()
                        .subList(first, last + 1));

                /* Trim the boundary words, retaining the style in effect at the start. */
                for (int wordIndex = first; wordIndex <= last; wordIndex++)
                {
                    String word = words.get(wordIndex - first);
                    int from = index == start.paragraph() && wordIndex == first ? start.offset() : 0;
                    int to = index == end.paragraph() && wordIndex == last ? end.offset() : word.length();
                    if (from != 0 || to != word.length())
                        words.set(wordIndex - first,
                                Word
                                        .insertIntoWord("", word.substring(from, to), 0,
                                                Word.getStyleFromWord(word, from))
                                        .word());
                }
                buffer.paragraphs.add(paragraph.withWords(words));
            }

            /* Copy both formats before clearing the selection. */
            buffer.recountWords();
            try
            {
                clipboard.copy(buffer);
            }
            catch (IOException | IllegalArgumentException e)
            {
                throw new FailedActionException("Could not copy to the clipboard: " + e.getMessage());
            }
            wordProcessor.nonmodalMessage(buffer.wordCount + " words copied to clipboard.");
            if (!keepSelection)
                unsetMark(document);
        }
    }

    /* Represent Cmd.Cut from navigate.lua. */
    public static class CutAction extends AbstractEditorAction implements VoidAction
    {
        private final CopyAction copy;

        @Inject
        public CutAction(WordProcessor wordProcessor, EventBus eventBus, CopyAction copy)
        {
            super(wordProcessor, eventBus);
            this.copy = copy;
        }

        @Override
        @Command
        public void execute() throws FailedActionException
        {
            /* Delete only after the selection has been copied successfully. */
            copy.execute(true);
            new DeleteAction(wordProcessor, eventBus).execute();
        }
    }

    /* Represent Cmd.Paste from navigate.lua. */
    public static class PasteAction extends AbstractEditorAction implements VoidAction
    {
        private final DocumentClipboard clipboard;

        @Inject
        public PasteAction(WordProcessor wordProcessor, EventBus eventBus, DocumentClipboard clipboard)
        {
            super(wordProcessor, eventBus);
            this.clipboard = clipboard;
        }

        @Override
        @Command
        public void execute() throws FailedActionException
        {
            /* Read and validate the clipboard before deleting any selected text. */
            Document buffer;
            try
            {
                buffer = clipboard.read();
            }
            catch (IOException | IllegalArgumentException e)
            {
                throw new FailedActionException("Could not read the clipboard: " + e.getMessage());
            }
            if (buffer == null)
                throw new FailedActionException();
            Document document = getCurrentDocument();
            if (document.markParagraph >= 0)
                new DeleteAction(wordProcessor, eventBus).execute();

            /* Split the destination word and splice in the clipboard's first word. */
            int index = document.cursorParagraph;
            int wordIndex = document.cursorWord;
            Paragraph destination = paragraph(document);
            String word = word(document);
            int offset = document.cursorOffset;
            String left = Word.deleteFromWord(word, offset, word.length());
            String right = Word.deleteFromWord(word, 0, offset);
            ArrayList<String> words = new ArrayList<>(destination.sub(0, wordIndex));
            Paragraph first = buffer.paragraphs.getFirst();
            words.add(Word
                    .insertIntoWord(first
                            .words()
                            .getFirst(), left, 0, 0)
                    .word());
            words.addAll(first.sub(1));

            ArrayList<Paragraph> pasted = new ArrayList<Paragraph>();
            Paragraph last = destination;
            if (buffer.paragraphs.size() > 1)
            {
                /* Copy whole interior paragraphs, keeping their paragraph styles. */
                pasted.add(destination.withWords(words));
                pasted.addAll(buffer.paragraphs.subList(1, buffer.paragraphs.size() - 1));
                last = buffer.paragraphs.getLast();
                words = new ArrayList<>(last.words());
            }

            /* Splice the surviving text onto the final word and leave the cursor at the join. */
            int lastWord = words.size() - 1;
            Word.InsertResult joined = Word.insertIntoWord(right, words.getLast(), 0, 0);
            words.set(lastWord, joined.word());
            words.addAll(destination.sub(wordIndex + 1));
            pasted.add(last.withWords(words));
            document.paragraphs.set(index, pasted.getFirst());
            document.paragraphs.addAll(index + 1, pasted.subList(1, pasted.size()));
            document.cursorParagraph = index + pasted.size() - 1;
            document.cursorWord = lastWord;
            document.cursorOffset = joined.endOffset();
            textChanged();
            wordProcessor.nonmodalMessage("Clipboard copied to cursor position.");
        }
    }
}
