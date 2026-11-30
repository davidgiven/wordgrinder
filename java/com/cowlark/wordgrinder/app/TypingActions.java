/* © 2008 David Given.
 * WordGrinder is licensed under the MIT open source licence. See the COPYING
 * file in this distribution for the full text.
 */
package com.cowlark.wordgrinder.app;

import com.cowlark.wordgrinder.document.Document;
import com.cowlark.wordgrinder.document.DocumentSet;
import com.cowlark.wordgrinder.document.DocumentStyle;
import com.cowlark.wordgrinder.document.Paragraph;
import com.cowlark.wordgrinder.document.Position;
import com.cowlark.wordgrinder.document.Word;
import com.cowlark.wordgrinder.ui.VoidAction;
import com.cowlark.wordgrinder.utils.Injector.Inject;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

import static com.cowlark.wordgrinder.ui.Action.ActionResult.FAILED;
import static com.cowlark.wordgrinder.ui.Action.ActionResult.SUCCEEDED;

/** Commands that edit document text or styles. */
public final class TypingActions
{
    /* Share document mutation helpers across editing actions. */
    private abstract static class TypingAction extends EditorAction
    {
        protected TypingAction(WordProcessor wordProcessor)
        {
            super(wordProcessor);
        }

        /* Mark the set dirty when stored text changes. */
        protected void textChanged()
        {
            DocumentSet set = getDocumentSet();
            set.changed = true;
            set.justChanged = true;
            getCurrentDocument().renumber();
            wordProcessor.queueRedraw();
        }

        /* Join the current paragraph to its successor while retaining its style. */
        protected boolean joinParagraph(Document document)
        {
            int index = document.cursorParagraph;
            if (index + 1 >= document.paragraphs.size())
                return false;

            Paragraph paragraph = paragraph(document);
            var words = new ArrayList<>(paragraph.words());
            words.addAll(document.paragraphs.get(index + 1).words());
            document.paragraphs.set(index, paragraph.withWords(words));
            document.paragraphs.remove(index + 1);
            textChanged();
            return true;
        }

        /* Merge two neighbouring styled words and leave the cursor at the join. */
        protected boolean joinWord(Document document)
        {
            Paragraph paragraph = paragraph(document);
            if (document.cursorWord + 1 == paragraph.words().size())
            {
                if (!joinParagraph(document))
                    return false;
                paragraph = paragraph(document);
            }

            int index = document.cursorWord;
            if (index + 1 >= paragraph.words().size())
                return false;
            Word.InsertResult joined = Word.insertIntoWord(
                    paragraph.words().get(index + 1), paragraph.words().get(index), 0, 0);
            if (joined.endOffset() < 0)
                return false;

            var words = new ArrayList<>(paragraph.words());
            words.set(index, joined.word());
            words.remove(index + 1);
            document.paragraphs.set(document.cursorParagraph, paragraph.withWords(words));
            document.cursorOffset = joined.endOffset();
            textChanged();
            return true;
        }

        /* Remove a styled range from the current word and retain the containing paragraph. */
        protected void deleteWordRange(Document document, int start, int end)
        {
            Paragraph paragraph = paragraph(document);
            int index = document.cursorWord;
            var words = new ArrayList<>(paragraph.words());
            words.set(index, Word.deleteFromWord(words.get(index), start, end));
            document.paragraphs.set(document.cursorParagraph, paragraph.withWords(words));
            textChanged();
        }

        /* Delete forward across characters, words or paragraphs. */
        protected boolean deleteNextCharacter(Document document)
        {
            int start = document.cursorOffset;
            int end = Word.nextCharInWord(word(document), start);
            if (end < 0)
                return joinWord(document);

            deleteWordRange(document, start, end);
            return true;
        }
    }

    /* Represent Cmd.InsertStringIntoWord from navigate.lua. */
    public static class InsertStringIntoWordAction extends TypingAction
    {
        /* Pass the injected processor to the shared typing action. */
        @Inject
        public InsertStringIntoWordAction(WordProcessor wordProcessor)
        {
            super(wordProcessor);
        }

        public ActionResult execute(String text)
        {
            /* Insert with the current typing style and preserve the surrounding text styles. */
            Document document = getCurrentDocument();
            Paragraph paragraph = paragraph(document);
            Word.InsertResult inserted = Word.insertIntoWord(word(document), text, document.cursorOffset,
                    wordProcessor.charStyle().getCurrentStyleHint());
            if (inserted.endOffset() < 0)
                return FAILED;

            /* Replace the word and leave the cursor just after the inserted text. */
            var words = new ArrayList<>(paragraph.words());
            words.set(document.cursorWord, inserted.word());
            document.paragraphs.set(document.cursorParagraph, paragraph.withWords(words));
            document.cursorOffset = inserted.endOffset();
            textChanged();
            return SUCCEEDED;
        }
    }

    /* Represent Cmd.InsertStringIntoParagraph from navigate.lua. */
    public static class InsertStringIntoParagraphAction extends TypingAction
    {
        /* Match runs of non-whitespace characters as Lua's [^%s]+ does. */
        private static final Pattern WORDS = Pattern.compile("\\S+");

        /* Pass the injected processor to the shared typing action. */
        @Inject
        public InsertStringIntoParagraphAction(WordProcessor wordProcessor)
        {
            super(wordProcessor);
        }

        public ActionResult execute(String text)
        {
            /* Insert the first word at the cursor, then split before each subsequent word. */
            var words = WORDS.matcher(text);
            var insert = new InsertStringIntoWordAction(wordProcessor);
            var split = new SplitCurrentWordAction(wordProcessor);
            boolean first = true;
            while (words.find())
            {
                if (!first)
                    split.execute();
                insert.execute(words.group());
                first = false;
            }
            return SUCCEEDED;
        }
    }

    /* Represent Cmd.SplitCurrentWord from navigate.lua. */
    public static class SplitCurrentWordAction extends TypingAction implements VoidAction
    {
        /* Pass the injected processor to the shared typing action. */
        @Inject
        public SplitCurrentWordAction(WordProcessor wordProcessor)
        {
            super(wordProcessor);
        }

        @Override
        public ActionResult execute()
        {
            /* Keep both halves in their original styles, including the surviving right-hand text. */
            Document document = getCurrentDocument();
            Paragraph paragraph = paragraph(document);
            String word = word(document);
            int offset = document.cursorOffset;
            String left = Word.deleteFromWord(word, offset, word.length());
            String right = Word.deleteFromWord(word, 0, offset);
            int newOffset = 0;

            /* Prime the new word so moving the cursor doesn't lose the user's style hint. */
            if (document.markParagraph < 0)
            {
                int hint = wordProcessor.charStyle().getCurrentStyleHint();
                String prime = Word.createStyleByte(hint);

                /* Follow the prime code with an unprime code to preserve the existing text style. */
                if (hint != 0)
                    prime += Word.createStyleByte(0);
                right = prime + right;
                newOffset = 1;
            }

            /* Place the cursor between the prime and unprime codes, ready for typing. */
            var words = new ArrayList<>(paragraph.words());
            words.set(document.cursorWord, left);
            document.cursorWord++;
            words.add(document.cursorWord, right);
            document.paragraphs.set(document.cursorParagraph, paragraph.withWords(words));
            document.cursorOffset = newOffset;
            textChanged();
            return SUCCEEDED;
        }
    }

    /* Represent Cmd.JoinWithNextParagraph from navigate.lua. */
    public static class JoinWithNextParagraphAction extends TypingAction implements VoidAction
    {
        /* Pass the injected processor to the shared typing action. */
        @Inject
        public JoinWithNextParagraphAction(WordProcessor wordProcessor)
        {
            super(wordProcessor);
        }

        @Override
        public ActionResult execute()
        {
            Document document = getCurrentDocument();
            return joinParagraph(document) ? SUCCEEDED : FAILED;
        }
    }

    /* Represent Cmd.JoinWithNextWord from navigate.lua. */
    public static class JoinWithNextWordAction extends TypingAction implements VoidAction
    {
        /* Pass the injected processor to the shared typing action. */
        @Inject
        public JoinWithNextWordAction(WordProcessor wordProcessor)
        {
            super(wordProcessor);
        }

        @Override
        public ActionResult execute()
        {
            Document document = getCurrentDocument();
            return joinWord(document) ? SUCCEEDED : FAILED;
        }
    }

    /* Represent Cmd.DeletePreviousChar from navigate.lua. */
    public static class DeletePreviousCharAction extends TypingAction implements VoidAction
    {
        /* Pass the injected processor to the shared typing action. */
        @Inject
        public DeletePreviousCharAction(WordProcessor wordProcessor)
        {
            super(wordProcessor);
        }

        @Override
        public ActionResult execute()
        {
            Document document = getCurrentDocument();
            return moveCharacterAcrossWords(document, false) && deleteNextCharacter(document) ? SUCCEEDED : FAILED;
        }
    }

    /* Represent Cmd.DeleteSelectionOrPreviousChar from navigate.lua. */
    public static class DeleteSelectionOrPreviousCharAction extends TypingAction implements VoidAction
    {
        /* Pass the injected processor to the shared typing action. */
        @Inject
        public DeleteSelectionOrPreviousCharAction(WordProcessor wordProcessor)
        {
            super(wordProcessor);
        }

        @Override
        public ActionResult execute()
        {
            if (getCurrentDocument().markParagraph >= 0)
                return new DeleteAction(wordProcessor).execute();
            return new DeletePreviousCharAction(wordProcessor).execute();
        }
    }

    /* Represent Cmd.DeleteNextChar from navigate.lua. */
    public static class DeleteNextCharAction extends TypingAction implements VoidAction
    {
        /* Pass the injected processor to the shared typing action. */
        @Inject
        public DeleteNextCharAction(WordProcessor wordProcessor)
        {
            super(wordProcessor);
        }

        @Override
        public ActionResult execute()
        {
            Document document = getCurrentDocument();
            return deleteNextCharacter(document) ? SUCCEEDED : FAILED;
        }
    }

    /* Represent Cmd.DeleteSelectionOrNextChar from navigate.lua. */
    public static class DeleteSelectionOrNextCharAction extends TypingAction implements VoidAction
    {
        /* Pass the injected processor to the shared typing action. */
        @Inject
        public DeleteSelectionOrNextCharAction(WordProcessor wordProcessor)
        {
            super(wordProcessor);
        }

        @Override
        public ActionResult execute()
        {
            if (getCurrentDocument().markParagraph >= 0)
                return new DeleteAction(wordProcessor).execute();
            return new DeleteNextCharAction(wordProcessor).execute();
        }
    }

    /* Represent Cmd.DeleteWordLeftOfCursor from navigate.lua. */
    public static class DeleteWordLeftOfCursorAction extends TypingAction implements VoidAction
    {
        /* Pass the injected processor to the shared typing action. */
        @Inject
        public DeleteWordLeftOfCursorAction(WordProcessor wordProcessor)
        {
            super(wordProcessor);
        }

        @Override
        public ActionResult execute()
        {
            Document document = getCurrentDocument();
            deleteWordRange(document, 0, document.cursorOffset);
            document.cursorOffset = 0;
            return SUCCEEDED;
        }
    }

    /* Represent Cmd.DeleteWord from navigate.lua. */
    public static class DeleteWordAction extends TypingAction implements VoidAction
    {
        /* Pass the injected processor to the shared typing action. */
        @Inject
        public DeleteWordAction(WordProcessor wordProcessor)
        {
            super(wordProcessor);
        }

        @Override
        public ActionResult execute()
        {
            Document document = getCurrentDocument();
            /* At a paragraph start Lua deletes backwards across the boundary. */
            if (document.cursorOffset == 0 && document.cursorWord == 0)
                return moveCharacterAcrossWords(document, false) && deleteNextCharacter(document)
                        ? SUCCEEDED : FAILED;
            if (document.cursorOffset == 0 && moveCharacterAcrossWords(document, false))
                deleteNextCharacter(document);

            /* Remove the whole current word, then join away its preceding boundary. */
            deleteWordRange(document, 0, word(document).length());
            document.cursorOffset = 0;
            if (document.cursorWord != 0 && moveCharacterAcrossWords(document, false))
                deleteNextCharacter(document);
            return SUCCEEDED;
        }
    }

    /* Represent Cmd.SplitCurrentParagraph from navigate.lua. */
    public static class SplitCurrentParagraphAction extends TypingAction implements VoidAction
    {
        /* Pass the injected processor to the shared typing action. */
        @Inject
        public SplitCurrentParagraphAction(WordProcessor wordProcessor)
        {
            super(wordProcessor);
        }

        @Override
        public ActionResult execute()
        {
            Document document = getCurrentDocument();
            Paragraph paragraph = paragraph(document);
            if (!paragraph.words().isEmpty() && (document.cursorWord == 0 || document.cursorOffset > 0))
            {
                /* At the beginning of a paragraph, split to give the new empty paragraph a word.
                 * Otherwise, only split if we're not at the beginning of a word. */
                new SplitCurrentWordAction(wordProcessor).execute();
                paragraph = paragraph(document);
            }

            /* Keep the first paragraph's style and use its next style for the second. */
            int index = document.cursorParagraph;
            int word = document.cursorWord;
            DocumentStyle style = paragraph.style();
            if (style.nextStyle() != null)
                style = wordProcessor.getDocumentStyles().getOrDefault(style.nextStyle(), style);
            var left = paragraph.sub(0, word);
            var right = paragraph.sub(word);
            Paragraph first = paragraph.withWords(left.isEmpty() ? List.of("") : left);
            Paragraph second = paragraph.withWords(right.isEmpty() ? List.of("") : right).withStyle(style);

            /* Insert the split and move the cursor to the beginning of the second paragraph. */
            document.paragraphs.set(index, first);
            document.paragraphs.add(index + 1, second);
            document.cursorParagraph = index + 1;
            document.cursorWord = 0;
            document.cursorOffset = 0;
            textChanged();
            return SUCCEEDED;
        }
    }

    /* Resolve the character style names shared by selection and typing commands. */
    private static int styleMask(String style)
    {
        return switch (style)
        {
            case "b" -> Word.BOLD;
            case "u" -> Word.UNDERLINE;
            case "i" -> Word.ITALIC;
            case "o" -> 0;
            default -> -1;
        };
    }

    /* Represent Cmd.ApplyStyleToSelection from navigate.lua. */
    public static class ApplyStyleToSelectionAction extends TypingAction
    {
        /* Pass the injected processor to the shared typing action. */
        @Inject
        public ApplyStyleToSelectionAction(WordProcessor wordProcessor)
        {
            super(wordProcessor);
        }

        public ActionResult execute(String style)
        {
            Document document = getCurrentDocument();
            if (document.markParagraph == -1)
                return FAILED;

            /* Resolve the Lua style masks and order the selection's endpoints. */
            int styleOr = styleMask(style);
            if (styleOr < 0)
                return FAILED;
            int styleAnd = style.equals("o") ? 0 : Word.STYLE_ALL;
            Position mark = new Position(document.markParagraph, document.markWord, document.markOffset);
            Position cursor = new Position(document.cursorParagraph, document.cursorWord, document.cursorOffset);
            boolean markFirst = mark.compareTo(cursor) <= 0;
            Position first = markFirst ? mark : cursor;
            Position last = markFirst ? cursor : mark;

            /* Apply the style to the selected part of each paragraph. */
            for (int p = first.paragraph(); p <= last.paragraph(); p++)
            {
                Paragraph paragraph = document.paragraphs.get(p);
                var words = new ArrayList<>(paragraph.words());
                int start = p == first.paragraph() ? first.word() : 0;
                int end = p == last.paragraph() ? last.word() : words.size() - 1;
                for (int w = start; w <= end; w++)
                {
                    String word = words.get(w);
                    int from = p == first.paragraph() && w == first.word() ? first.offset() : 0;
                    int to = p == last.paragraph() && w == last.word() ? last.offset() : word.length();
                    boolean atCursor = p == cursor.paragraph() && w == cursor.word();
                    Word.StyleResult styled = Word.applyStyleToWord(
                            word, styleOr, styleAnd, from, to, atCursor ? cursor.offset() : 0);
                    words.set(w, styled.word());
                    if (atCursor)
                        document.cursorOffset = styled.cursorOffset();
                }
                document.paragraphs.set(p, paragraph.withWords(words));
            }

            /* Clear the selection and mark the document set dirty. */
            unsetMark(document);
            textChanged();
            return SUCCEEDED;
        }
    }

    /* Represent Cmd.SetStyle from navigate.lua. */
    public static class SetStyleAction extends TypingAction
    {
        /* Pass the injected processor to the shared typing action. */
        @Inject
        public SetStyleAction(WordProcessor wordProcessor)
        {
            super(wordProcessor);
        }

        public ActionResult execute(String style)
        {
            if (getCurrentDocument().markParagraph >= 0)
                return new ApplyStyleToSelectionAction(wordProcessor).execute(style);

            /* Toggle the requested typing style, or clear all style bits for normal. */
            int mask = styleMask(style);
            if (mask < 0)
                return FAILED;
            wordProcessor.charStyle().setCurrentStyleHint(mask, mask == 0 ? 0 : Word.STYLE_ALL);
            wordProcessor.queueRedraw();
            return SUCCEEDED;
        }
    }

    /* Represent Cmd.ChangeParagraphStyle from navigate.lua. */
    public static class ChangeParagraphStyleAction extends TypingAction
    {
        /* Pass the injected processor to the shared typing action. */
        @Inject
        public ChangeParagraphStyleAction(WordProcessor wordProcessor)
        {
            super(wordProcessor);
        }

        public ActionResult execute(String style)
        {
            DocumentStyle replacement = wordProcessor.getDocumentStyles().get(style);
            if (replacement == null)
            {
                wordProcessor.modalMessage("Unknown paragraph style",
                        "Sorry! I don't recognise that style. (This user interface will be improved.)");
                return FAILED;
            }

            /* Include every paragraph touched by the selection, in either direction. */
            Document document = getCurrentDocument();
            int first = document.cursorParagraph;
            int last = document.cursorParagraph;
            if (document.markParagraph >= 0)
            {
                first = Math.min(first, document.markParagraph);
                last = Math.max(last, document.markParagraph);
            }
            for (int index = first; index <= last; index++)
                document.paragraphs.set(index, document.paragraphs.get(index).withStyle(replacement));

            /* Mark the document set dirty and clear the selection. */
            textChanged();
            unsetMark(document);
            return SUCCEEDED;
        }
    }

    /* Represent Cmd.TypeWhileSelected from navigate.lua. */
    public static class TypeWhileSelectedAction extends TypingAction implements VoidAction
    {
        /* Pass the injected processor to the shared typing action. */
        @Inject
        public TypeWhileSelectedAction(WordProcessor wordProcessor)
        {
            super(wordProcessor);
        }

        @Override
        public ActionResult execute()
        {
            /* Typing replaces a non-sticky selection. */
            Document document = getCurrentDocument();
            if (document.markParagraph >= 0 && !document.stickySelection)
                return new DeleteAction(wordProcessor).execute();
            return SUCCEEDED;
        }
    }

    /* Represent Cmd.Cut from navigate.lua. */
    public static class CutAction extends TypingAction implements VoidAction
    {
        /* Pass the injected processor to the shared typing action. */
        @Inject
        public CutAction(WordProcessor wordProcessor)
        {
            super(wordProcessor);
        }

        @Override
        public ActionResult execute()
        {
            throw new UnsupportedOperationException("Cut is not implemented");
        }
    }

    /* Represent Cmd.Paste from navigate.lua. */
    public static class PasteAction extends TypingAction implements VoidAction
    {
        /* Pass the injected processor to the shared typing action. */
        @Inject
        public PasteAction(WordProcessor wordProcessor)
        {
            super(wordProcessor);
        }

        @Override
        public ActionResult execute()
        {
            throw new UnsupportedOperationException("Paste is not implemented");
        }
    }

    /* Represent Cmd.Delete from navigate.lua. */
    public static class DeleteAction extends TypingAction implements VoidAction
    {
        /* Pass the injected processor to the shared typing action. */
        @Inject
        public DeleteAction(WordProcessor wordProcessor)
        {
            super(wordProcessor);
        }

        @Override
        public ActionResult execute()
        {
            Document document = getCurrentDocument();
            if (document.markParagraph < 0)
                return FAILED;

            /* Order the selection endpoints before changing the document. */
            var mark = new Position(document.markParagraph, document.markWord, document.markOffset);
            var cursor = new Position(document.cursorParagraph, document.cursorWord, document.cursorOffset);
            boolean markFirst = mark.compareTo(cursor) <= 0;
            Position start = markFirst ? mark : cursor;
            Position end = markFirst ? cursor : mark;

            /* Split at the beginning and end of the selection, retaining the styles of both areas. */
            Paragraph first = document.paragraphs.get(start.paragraph());
            Paragraph last = document.paragraphs.get(end.paragraph());
            String firstWord = first.words().get(start.word());
            String left = Word.deleteFromWord(firstWord, start.offset(), firstWord.length());
            String right = Word.deleteFromWord(last.words().get(end.word()), 0, end.offset());
            var words = new ArrayList<>(first.sub(0, start.word()));

            /* Merge the two areas together again. Preserve a word boundary at the start. */
            Word.InsertResult joined = Word.insertIntoWord(right, left, 0, 0);
            words.add(joined.word());
            words.addAll(last.sub(end.word() + 1));
            Paragraph replacement = first.withWords(words);

            /* Delete the selected paragraphs and replace their surviving parts with the merged paragraph. */
            document.paragraphs.set(start.paragraph(), replacement);
            document.paragraphs.subList(start.paragraph() + 1, end.paragraph() + 1).clear();
            document.cursorParagraph = start.paragraph();
            document.cursorWord = start.word();
            document.cursorOffset = joined.endOffset();
            textChanged();
            wordProcessor.nonmodalMessage("Selected area deleted.");
            unsetMark(document);
            return SUCCEEDED;
        }
    }

    /* Represent Cmd.ReplaceThenFind from navigate.lua. */
    public static class ReplaceThenFindAction extends TypingAction implements VoidAction
    {
        /* Pass the injected processor to the shared typing action. */
        @Inject
        public ReplaceThenFindAction(WordProcessor wordProcessor)
        {
            super(wordProcessor);
        }

        @Override
        public ActionResult execute()
        {
            throw new UnsupportedOperationException("ReplaceThenFind is not implemented");
        }
    }
}
