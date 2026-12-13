/* © 2008 David Given.
 * WordGrinder is licensed under the MIT open source licence. See the COPYING
 * file in this distribution for the full text.
 */
package com.cowlark.wordgrinder.app;

import com.cowlark.wordgrinder.document.Document;
import com.cowlark.wordgrinder.document.DocumentStyle;
import com.cowlark.wordgrinder.document.Paragraph;
import com.cowlark.wordgrinder.document.Position;
import com.cowlark.wordgrinder.document.Word;
import com.cowlark.wordgrinder.eventbus.EventBus;
import com.cowlark.wordgrinder.ui.FailedActionException;
import com.cowlark.wordgrinder.ui.VoidAction;
import com.cowlark.wordgrinder.utils.Injector.Inject;
import com.google.common.collect.ImmutableList;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static java.lang.Math.max;
import static java.lang.Math.min;

/**
 * Commands that edit document text or styles.
 */
public final class TypingActions
{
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

    /* Share document mutation helpers across editing actions. */
    private abstract static class TypingAction extends AbstractEditorAction
    {
        protected TypingAction(WordProcessor wordProcessor, EventBus eventBus)
        {
            super(wordProcessor, eventBus);
        }

        /* Join the current paragraph to its successor while retaining its style. */
        protected boolean joinParagraph(Document document)
        {
            int index = document.getCursor().paragraph();
            if (index + 1 >= document.getParagraphs().size())
                return false;

            Paragraph paragraph = paragraph(document);
            ArrayList<String> words = new ArrayList<>(paragraph.getWords());
            words.addAll(document.getParagraphs()
                    .get(index + 1)
                    .getWords());
            document.setParagraph(index, paragraph.withWords(words));
            document.removeParagraph(index + 1);
            textChanged();
            return true;
        }

        /* Merge two neighbouring styled words and leave the cursor at the join. */
        protected boolean joinWord(Document document)
        {
            Paragraph paragraph = paragraph(document);
            if (document.getCursor().word() + 1 == paragraph
                    .getWords()
                    .size())
            {
                if (!joinParagraph(document))
                    return false;
                paragraph = paragraph(document);
            }

            int index = document.getCursor().word();
            if (index + 1 >= paragraph
                    .getWords()
                    .size())
                return false;
            Word.InsertResult joined = Word.insertIntoWord(
                    paragraph
                            .getWords()
                            .get(index + 1),
                    paragraph
                            .getWords()
                            .get(index),
                    0,
                    0);
            if (joined.endOffset() < 0)
                return false;

            ArrayList<String> words = new ArrayList<>(paragraph.getWords());
            words.set(index, joined.word());
            words.remove(index + 1);
            document.setParagraph(document.getCursor().paragraph(), paragraph.withWords(words));
            document.setCursor(document.getCursor().withOffset(joined.endOffset()));
            textChanged();
            return true;
        }

        /* Remove a styled range from the current word and retain the containing paragraph. */
        protected void deleteWordRange(Document document, int start, int end)
        {
            Paragraph paragraph = paragraph(document);
            int index = document.getCursor().word();
            ArrayList<String> words = new ArrayList<>(paragraph.getWords());
            words.set(index, Word.deleteFromWord(words.get(index), start, end));
            document.setParagraph(document.getCursor().paragraph(), paragraph.withWords(words));
            textChanged();
        }

        /* Delete forward across characters, words or paragraphs. */
        protected boolean deleteNextCharacter(Document document)
        {
            int start = document.getCursor().offset();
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
        public InsertStringIntoWordAction(WordProcessor wordProcessor, EventBus eventBus)
        {
            super(wordProcessor, eventBus);
        }

        public void execute(String text) throws FailedActionException
        {
            /* Insert with the current typing style and preserve the surrounding text styles. */
            Document document = getCurrentDocument();
            Paragraph paragraph = paragraph(document);
            Word.InsertResult inserted = Word.insertIntoWord(word(document), text, document.getCursor().offset(),
                    wordProcessor
                            .charStyle()
                            .getCurrentStyleHint());
            if (inserted.endOffset() < 0)
                throw new FailedActionException();

            /* Replace the word and leave the cursor just after the inserted text. */
            ArrayList<String> words = new ArrayList<>(paragraph.getWords());
            words.set(document.getCursor().word(), inserted.word());
            document.setParagraph(document.getCursor().paragraph(), paragraph.withWords(words));
            document.setCursor(document.getCursor().withOffset(inserted.endOffset()));
            textChanged();
        }
    }

    /* Represent Cmd.InsertStringIntoParagraph from navigate.lua. */
    public static class InsertStringIntoParagraphAction extends TypingAction
    {
        /* Match runs of non-whitespace characters as Lua's [^%s]+ does. */
        private static final Pattern WORDS = Pattern.compile("\\S+");

        /* Pass the injected processor to the shared typing action. */
        @Inject
        public InsertStringIntoParagraphAction(WordProcessor wordProcessor, EventBus eventBus)
        {
            super(wordProcessor, eventBus);
        }

        public void execute(String text) throws FailedActionException
        {
            /* Insert the first word at the cursor, then split before each subsequent word. */
            Matcher words = WORDS.matcher(text);
            InsertStringIntoWordAction insert = new InsertStringIntoWordAction(wordProcessor, eventBus);
            SplitCurrentWordAction split = new SplitCurrentWordAction(wordProcessor, eventBus);
            boolean first = true;
            while (words.find())
            {
                if (!first)
                    split.execute();
                insert.execute(words.group());
                first = false;
            }
        }
    }

    /* Represent Cmd.SplitCurrentWord from navigate.lua. */
    public static class SplitCurrentWordAction extends TypingAction implements VoidAction
    {
        /* Pass the injected processor to the shared typing action. */
        @Inject
        public SplitCurrentWordAction(WordProcessor wordProcessor, EventBus eventBus)
        {
            super(wordProcessor, eventBus);
        }

        @Override
        public void execute() throws FailedActionException
        {
            /* Keep both halves in their original styles, including the surviving right-hand text. */
            Document document = getCurrentDocument();
            Paragraph paragraph = paragraph(document);
            String word = word(document);
            int offset = document.getCursor().offset();
            String left = Word.deleteFromWord(word, offset, word.length());
            String right = Word.deleteFromWord(word, 0, offset);
            int newOffset = 0;

            /* Prime the new word so moving the cursor doesn't lose the user's style hint. */
            if (document.getMark() == null)
            {
                int hint = wordProcessor
                        .charStyle()
                        .getCurrentStyleHint();
                String prime = Word.createStyleByte(hint);

                /* Follow the prime code with an unprime code to preserve the existing text style. */
                if (hint != 0)
                    prime += Word.createStyleByte(0);
                right = prime + right;
                newOffset = 1;
            }

            /* Place the cursor between the prime and unprime codes, ready for typing. */
            ArrayList<String> words = new ArrayList<>(paragraph.getWords());
            Position cursor = document.getCursor();
            words.set(cursor.word(), left);
            words.add(cursor.word() + 1, right);
            document.setParagraph(cursor.paragraph(), paragraph.withWords(words));
            document.setCursor(new Position(cursor.paragraph(), cursor.word() + 1, newOffset));
            textChanged();
        }
    }

    /* Represent Cmd.JoinWithNextParagraph from navigate.lua. */
    public static class JoinWithNextParagraphAction extends TypingAction implements VoidAction
    {
        /* Pass the injected processor to the shared typing action. */
        @Inject
        public JoinWithNextParagraphAction(WordProcessor wordProcessor, EventBus eventBus)
        {
            super(wordProcessor, eventBus);
        }

        @Override
        public void execute() throws FailedActionException
        {
            Document document = getCurrentDocument();
            if (!joinParagraph(document))
                throw new FailedActionException();
        }
    }

    /* Represent Cmd.JoinWithNextWord from navigate.lua. */
    public static class JoinWithNextWordAction extends TypingAction implements VoidAction
    {
        /* Pass the injected processor to the shared typing action. */
        @Inject
        public JoinWithNextWordAction(WordProcessor wordProcessor, EventBus eventBus)
        {
            super(wordProcessor, eventBus);
        }

        @Override
        public void execute() throws FailedActionException
        {
            Document document = getCurrentDocument();
            if (!joinWord(document))
                throw new FailedActionException();
        }
    }

    /* Represent Cmd.DeletePreviousChar from navigate.lua. */
    public static class DeletePreviousCharAction extends TypingAction implements VoidAction
    {
        /* Pass the injected processor to the shared typing action. */
        @Inject
        public DeletePreviousCharAction(WordProcessor wordProcessor, EventBus eventBus)
        {
            super(wordProcessor, eventBus);
        }

        @Override
        public void execute() throws FailedActionException
        {
            Document document = getCurrentDocument();
            if (!moveCharacterAcrossWords(document, false) || !deleteNextCharacter(document))
                throw new FailedActionException();
        }
    }

    /* Represent Cmd.DeleteSelectionOrPreviousChar from navigate.lua. */
    public static class DeleteSelectionOrPreviousCharAction extends TypingAction implements VoidAction
    {
        /* Pass the injected processor to the shared typing action. */
        @Inject
        public DeleteSelectionOrPreviousCharAction(WordProcessor wordProcessor, EventBus eventBus)
        {
            super(wordProcessor, eventBus);
        }

        @Override
        public void execute() throws FailedActionException
        {
            if (getCurrentDocument().getMark() != null)
                new DeleteAction(wordProcessor, eventBus).execute();
            else
                new DeletePreviousCharAction(wordProcessor, eventBus).execute();
        }
    }

    /* Represent Cmd.DeleteNextChar from navigate.lua. */
    public static class DeleteNextCharAction extends TypingAction implements VoidAction
    {
        /* Pass the injected processor to the shared typing action. */
        @Inject
        public DeleteNextCharAction(WordProcessor wordProcessor, EventBus eventBus)
        {
            super(wordProcessor, eventBus);
        }

        @Override
        public void execute() throws FailedActionException
        {
            Document document = getCurrentDocument();
            if (!deleteNextCharacter(document))
                throw new FailedActionException();
        }
    }

    /* Represent Cmd.DeleteSelectionOrNextChar from navigate.lua. */
    public static class DeleteSelectionOrNextCharAction extends TypingAction implements VoidAction
    {
        /* Pass the injected processor to the shared typing action. */
        @Inject
        public DeleteSelectionOrNextCharAction(WordProcessor wordProcessor, EventBus eventBus)
        {
            super(wordProcessor, eventBus);
        }

        @Override
        public void execute() throws FailedActionException
        {
            if (getCurrentDocument().getMark() != null)
                new DeleteAction(wordProcessor, eventBus).execute();
            else
                new DeleteNextCharAction(wordProcessor, eventBus).execute();
        }
    }

    /* Represent Cmd.DeleteWordLeftOfCursor from navigate.lua. */
    public static class DeleteWordLeftOfCursorAction extends TypingAction implements VoidAction
    {
        /* Pass the injected processor to the shared typing action. */
        @Inject
        public DeleteWordLeftOfCursorAction(WordProcessor wordProcessor, EventBus eventBus)
        {
            super(wordProcessor, eventBus);
        }

        @Override
        public void execute() throws FailedActionException
        {
            Document document = getCurrentDocument();
            deleteWordRange(document, 0, document.getCursor().offset());
            document.setCursor(document.getCursor().withOffset(0));
        }
    }

    /* Represent Cmd.DeleteWord from navigate.lua. */
    public static class DeleteWordAction extends TypingAction implements VoidAction
    {
        /* Pass the injected processor to the shared typing action. */
        @Inject
        public DeleteWordAction(WordProcessor wordProcessor, EventBus eventBus)
        {
            super(wordProcessor, eventBus);
        }

        @Override
        public void execute() throws FailedActionException
        {
            Document document = getCurrentDocument();
            /* At a paragraph start Lua deletes backwards across the boundary. */
            if (document.getCursor().offset() == 0 && document.getCursor().word() == 0)
            {
                if (!moveCharacterAcrossWords(document, false) || !deleteNextCharacter(document))
                    throw new FailedActionException();
                return;
            }
            if (document.getCursor().offset() == 0 && moveCharacterAcrossWords(document, false))
                deleteNextCharacter(document);

            /* Remove the whole current word, then join away its preceding boundary. */
            deleteWordRange(document, 0, word(document).length());
            document.setCursor(document.getCursor().withOffset(0));
            if (document.getCursor().word() != 0 && moveCharacterAcrossWords(document, false))
                deleteNextCharacter(document);
        }
    }

    /* Represent Cmd.SplitCurrentParagraph from navigate.lua. */
    public static class SplitCurrentParagraphAction extends TypingAction implements VoidAction
    {
        /* Pass the injected processor to the shared typing action. */
        @Inject
        public SplitCurrentParagraphAction(WordProcessor wordProcessor, EventBus eventBus)
        {
            super(wordProcessor, eventBus);
        }

        @Override
        public void execute() throws FailedActionException
        {
            Document document = getCurrentDocument();
            Paragraph paragraph = paragraph(document);
            if (!paragraph
                    .getWords()
                    .isEmpty() && (document.getCursor().word() == 0 || document.getCursor().offset() > 0))
            {
                /* At the beginning of a paragraph, split to give the new empty paragraph a word.
                 * Otherwise, only split if we're not at the beginning of a word. */
                new SplitCurrentWordAction(wordProcessor, eventBus).execute();
                paragraph = paragraph(document);
            }

            /* Keep the first paragraph's style and use its next style for the second. */
            int index = document.getCursor().paragraph();
            int word = document.getCursor().word();
            Map<String, DocumentStyle> styles = wordProcessor.getDocumentStyles();
            DocumentStyle style = document.styleAt(index, styles);
            String nextStyle = style.nextStyle();
            if (nextStyle == null || !styles.containsKey(nextStyle))
                nextStyle = paragraph.getStyle();
            ImmutableList<String> left = paragraph.sub(0, word);
            ImmutableList<String> right = paragraph.sub(word);
            Paragraph first = paragraph.withWords(left.isEmpty() ? List.of("") : left);
            Paragraph second = paragraph
                    .withWords(right.isEmpty() ? List.of("") : right)
                    .withStyle(nextStyle);

            /* Insert the split and move the cursor to the beginning of the second paragraph. */
            document.setParagraph(index, first);
            document.insertParagraph(index + 1, second);
            document.setCursor(new Position(index + 1, 0, 0));
            textChanged();
        }
    }

    /* Represent Cmd.ApplyStyleToSelection from navigate.lua. */
    public static class ApplyStyleToSelectionAction extends TypingAction
    {
        /* Pass the injected processor to the shared typing action. */
        @Inject
        public ApplyStyleToSelectionAction(WordProcessor wordProcessor, EventBus eventBus)
        {
            super(wordProcessor, eventBus);
        }

        public void execute(String style) throws FailedActionException
        {
            Document document = getCurrentDocument();
            Position mark = document.getMark();
            if (mark == null)
                throw new FailedActionException();

            /* Resolve the Lua style masks and order the selection's endpoints. */
            int styleOr = styleMask(style);
            if (styleOr < 0)
                throw new FailedActionException();
            int styleAnd = style.equals("o") ? 0 : Word.STYLE_ALL;
            Position cursor = document.getCursor();
            boolean markFirst = mark.compareTo(cursor) <= 0;
            Position first = markFirst ? mark : cursor;
            Position last = markFirst ? cursor : mark;

            /* Apply the style to the selected part of each paragraph. */
            for (int p = first.paragraph(); p <= last.paragraph(); p++)
            {
                Paragraph paragraph = document.getParagraphs().get(p);
                ArrayList<String> words = new ArrayList<>(paragraph.getWords());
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
                        document.setCursor(document.getCursor().withOffset(styled.cursorOffset()));
                }
                document.setParagraph(p, paragraph.withWords(words));
            }

            /* Clear the selection and mark the document set dirty. */
            unsetMark(document);
            textChanged();
        }
    }

    /* Represent Cmd.SetStyle from navigate.lua. */
    public static class SetStyleAction extends TypingAction
    {
        /* Pass the injected processor to the shared typing action. */
        @Inject
        public SetStyleAction(WordProcessor wordProcessor, EventBus eventBus)
        {
            super(wordProcessor, eventBus);
        }

        public void execute(String style) throws FailedActionException
        {
            if (getCurrentDocument().getMark() != null)
            {
                new ApplyStyleToSelectionAction(wordProcessor, eventBus).execute(style);
                return;
            }

            /* Toggle the requested typing style, or clear all style bits for normal. */
            int mask = styleMask(style);
            if (mask < 0)
                throw new FailedActionException();
            wordProcessor
                    .charStyle()
                    .setCurrentStyleHint(mask, mask == 0 ? 0 : Word.STYLE_ALL);
            queueAsyncRedraw();
        }
    }

    /* Represent Cmd.ChangeParagraphStyle from navigate.lua. */
    public static class ChangeParagraphStyleAction extends TypingAction
    {
        /* Pass the injected processor to the shared typing action. */
        @Inject
        public ChangeParagraphStyleAction(WordProcessor wordProcessor, EventBus eventBus)
        {
            super(wordProcessor, eventBus);
        }

        public void execute(String style) throws FailedActionException
        {
            DocumentStyle replacement = wordProcessor
                    .getDocumentStyles()
                    .get(style);
            if (replacement == null)
            {
                wordProcessor.modalMessage("Unknown paragraph style",
                        "Sorry! I don't recognise that style. (This user interface will be improved.)");
                throw new FailedActionException();
            }

            /* Include every paragraph touched by the selection, in either direction. */
            Document document = getCurrentDocument();
            int first = document.getCursor().paragraph();
            int last = document.getCursor().paragraph();
            Position mark = document.getMark();
            if (mark != null)
            {
                first = min(first, mark.paragraph());
                last = max(last, mark.paragraph());
            }
            for (int index = first; index <= last; index++)
                document.setParagraph(index,
                        document.getParagraphs()
                                .get(index)
                                .withStyle(replacement.name()));

            /* Mark the document set dirty and clear the selection. */
            textChanged();
            unsetMark(document);
        }
    }

    /* Represent Cmd.TypeWhileSelected from navigate.lua. */
    public static class TypeWhileSelectedAction extends TypingAction implements VoidAction
    {
        /* Pass the injected processor to the shared typing action. */
        @Inject
        public TypeWhileSelectedAction(WordProcessor wordProcessor, EventBus eventBus)
        {
            super(wordProcessor, eventBus);
        }

        @Override
        public void execute() throws FailedActionException
        {
            /* Typing replaces a non-sticky selection. */
            Document document = getCurrentDocument();
            if (document.getMark() != null && !document.isStickySelection())
                new DeleteAction(wordProcessor, eventBus).execute();
        }
    }

    /* Represent Cmd.Delete from navigate.lua. */
    public static class DeleteAction extends TypingAction implements VoidAction
    {
        /* Pass the injected processor to the shared typing action. */
        @Inject
        public DeleteAction(WordProcessor wordProcessor, EventBus eventBus)
        {
            super(wordProcessor, eventBus);
        }

        @Override
        public void execute() throws FailedActionException
        {
            Document document = getCurrentDocument();
            Position mark = document.getMark();
            if (mark == null)
                throw new FailedActionException();

            /* Order the selection endpoints before changing the document. */
            Position cursor = document.getCursor();
            boolean markFirst = mark.compareTo(cursor) <= 0;
            Position start = markFirst ? mark : cursor;
            Position end = markFirst ? cursor : mark;

            /* Split at the beginning and end of the selection, retaining the styles of both areas. */
            Paragraph first = document.getParagraphs().get(start.paragraph());
            Paragraph last = document.getParagraphs().get(end.paragraph());
            String firstWord = first
                    .getWords()
                    .get(start.word());
            String left = Word.deleteFromWord(firstWord, start.offset(), firstWord.length());
            String right = Word.deleteFromWord(last
                    .getWords()
                    .get(end.word()), 0, end.offset());
            ArrayList<String> words = new ArrayList<>(first.sub(0, start.word()));

            /* Merge the two areas together again. Preserve a word boundary at the start. */
            Word.InsertResult joined = Word.insertIntoWord(right, left, 0, 0);
            words.add(joined.word());
            words.addAll(last.sub(end.word() + 1));
            Paragraph replacement = first.withWords(words);

            /* Delete the selected paragraphs and replace their surviving parts with the merged paragraph. */
            document.setParagraph(start.paragraph(), replacement);
            document.removeParagraphs(start.paragraph() + 1, end.paragraph() + 1);
            document.setCursor(new Position(start.paragraph(), start.word(), joined.endOffset()));
            textChanged();
            wordProcessor.nonmodalMessage("Selected area deleted.");
            unsetMark(document);
        }
    }
}
