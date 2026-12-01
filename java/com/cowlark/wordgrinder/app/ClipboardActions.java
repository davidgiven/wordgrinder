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
import com.cowlark.wordgrinder.fileio.DocumentClipboard;
import com.cowlark.wordgrinder.ui.VoidAction;
import com.cowlark.wordgrinder.utils.Injector.Inject;
import java.io.IOException;
import java.util.ArrayList;

import static com.cowlark.wordgrinder.ui.Action.ActionResult.FAILED;
import static com.cowlark.wordgrinder.ui.Action.ActionResult.SUCCEEDED;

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
        public CopyAction(WordProcessor wordProcessor, DocumentClipboard clipboard)
        {
            super(wordProcessor);
            this.clipboard = clipboard;
        }

        @Override
        public ActionResult execute()
        {
            return execute(false);
        }

        public ActionResult execute(boolean keepSelection)
        {
            var document = getCurrentDocument();
            if (document.markParagraph < 0)
                return FAILED;

            /* Order the selection and copy all the paragraphs from the selected area. */
            var mark = new Position(document.markParagraph, document.markWord, document.markOffset);
            var cursor = new Position(document.cursorParagraph, document.cursorWord, document.cursorOffset);
            boolean markFirst = mark.compareTo(cursor) <= 0;
            Position start = markFirst ? mark : cursor;
            Position end = markFirst ? cursor : mark;
            var buffer = new Document();
            buffer.paragraphs.clear();
            for (int index = start.paragraph(); index <= end.paragraph(); index++)
            {
                Paragraph paragraph = document.paragraphs.get(index);
                int first = index == start.paragraph() ? start.word() : 0;
                int last = index == end.paragraph() ? end.word() : paragraph
                        .words()
                        .size() - 1;
                var words = new ArrayList<>(paragraph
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
                return new ActionResult("Could not copy to the clipboard: " + e.getMessage());
            }
            wordProcessor.nonmodalMessage(buffer.wordCount + " words copied to clipboard.");
            if (!keepSelection)
                unsetMark(document);
            return SUCCEEDED;
        }
    }

    /* Represent Cmd.Cut from navigate.lua. */
    public static class CutAction extends AbstractEditorAction implements VoidAction
    {
        private final CopyAction copy;

        @Inject
        public CutAction(WordProcessor wordProcessor, CopyAction copy)
        {
            super(wordProcessor);
            this.copy = copy;
        }

        @Override
        public ActionResult execute()
        {
            /* Delete only after the selection has been copied successfully. */
            ActionResult result = copy.execute(true);
            return result == SUCCEEDED ? new DeleteAction(wordProcessor).execute() : result;
        }
    }

    /* Represent Cmd.Paste from navigate.lua. */
    public static class PasteAction extends AbstractEditorAction implements VoidAction
    {
        private final DocumentClipboard clipboard;

        @Inject
        public PasteAction(WordProcessor wordProcessor, DocumentClipboard clipboard)
        {
            super(wordProcessor);
            this.clipboard = clipboard;
        }

        @Override
        public ActionResult execute()
        {
            /* Read and validate the clipboard before deleting any selected text. */
            Document buffer;
            try
            {
                buffer = clipboard.read();
            }
            catch (IOException | IllegalArgumentException e)
            {
                return new ActionResult("Could not read the clipboard: " + e.getMessage());
            }
            if (buffer == null)
                return FAILED;
            Document document = getCurrentDocument();
            if (document.markParagraph >= 0 && new DeleteAction(wordProcessor).execute() != SUCCEEDED)
                return FAILED;

            /* Split the destination word and splice in the clipboard's first word. */
            int index = document.cursorParagraph;
            int wordIndex = document.cursorWord;
            Paragraph destination = paragraph(document);
            String word = word(document);
            int offset = document.cursorOffset;
            String left = Word.deleteFromWord(word, offset, word.length());
            String right = Word.deleteFromWord(word, 0, offset);
            var words = new ArrayList<>(destination.sub(0, wordIndex));
            var first = buffer.paragraphs.getFirst();
            words.add(Word
                    .insertIntoWord(first
                            .words()
                            .getFirst(), left, 0, 0)
                    .word());
            words.addAll(first.sub(1));

            var pasted = new ArrayList<Paragraph>();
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
            var joined = Word.insertIntoWord(right, words.getLast(), 0, 0);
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
            return SUCCEEDED;
        }
    }
}
