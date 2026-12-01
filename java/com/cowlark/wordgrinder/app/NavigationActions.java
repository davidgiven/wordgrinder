/* © 2008 David Given.
 * WordGrinder is licensed under the MIT open source licence. See the COPYING
 * file in this distribution for the full text.
 */
package com.cowlark.wordgrinder.app;

import com.cowlark.wordgrinder.document.Document;
import com.cowlark.wordgrinder.document.Paragraph;
import com.cowlark.wordgrinder.ui.VoidAction;
import com.cowlark.wordgrinder.utils.Injector.Inject;
import org.jspecify.annotations.Nullable;

import static com.cowlark.wordgrinder.ui.Action.ActionResult.FAILED;
import static com.cowlark.wordgrinder.ui.Action.ActionResult.SUCCEEDED;
import static java.lang.Math.clamp;

public class NavigationActions
{
    /* Represent Cmd.GotoBeginningOfWord from navigate.lua. */
    public static class GotoBeginningOfWordAction extends AbstractEditorAction implements VoidAction
    {
        /* Pass the injected processor to the shared navigation action. */
        @Inject
        public GotoBeginningOfWordAction(WordProcessor wordProcessor)
        {
            super(wordProcessor);
        }

        @Override
        public ActionResult execute()
        {
            Document document = getCurrentDocument();
            document.cursorOffset = 0;
            queueAsyncRedraw();
            return SUCCEEDED;
        }
    }

    /* Represent Cmd.GotoEndOfWord from navigate.lua. */
    public static class GotoEndOfWordAction extends AbstractEditorAction implements VoidAction
    {
        /* Pass the injected processor to the shared navigation action. */
        @Inject
        public GotoEndOfWordAction(WordProcessor wordProcessor)
        {
            super(wordProcessor);
        }

        @Override
        public ActionResult execute()
        {
            Document document = getCurrentDocument();
            document.cursorOffset = word(document).length();
            queueAsyncRedraw();
            return SUCCEEDED;
        }
    }

    /* Represent Cmd.GotoBeginningOfParagraph from navigate.lua. */
    public static class GotoBeginningOfParagraphAction extends AbstractEditorAction implements VoidAction
    {
        /* Pass the injected processor to the shared navigation action. */
        @Inject
        public GotoBeginningOfParagraphAction(WordProcessor wordProcessor)
        {
            super(wordProcessor);
        }

        @Override
        public ActionResult execute()
        {
            Document document = getCurrentDocument();
            document.cursorWord = 0;
            document.cursorOffset = 0;
            queueAsyncRedraw();
            return SUCCEEDED;
        }
    }

    /* Represent Cmd.GotoEndOfParagraph from navigate.lua. */
    public static class GotoEndOfParagraphAction extends AbstractEditorAction implements VoidAction
    {
        /* Pass the injected processor to the shared navigation action. */
        @Inject
        public GotoEndOfParagraphAction(WordProcessor wordProcessor)
        {
            super(wordProcessor);
        }

        @Override
        public ActionResult execute()
        {
            Document document = getCurrentDocument();
            endOfParagraph(document);
            queueAsyncRedraw();
            return SUCCEEDED;
        }
    }

    /* Represent Cmd.GotoBeginningOfDocument from navigate.lua. */
    public static class GotoBeginningOfDocumentAction extends AbstractEditorAction implements VoidAction
    {
        /* Pass the injected processor to the shared navigation action. */
        @Inject
        public GotoBeginningOfDocumentAction(WordProcessor wordProcessor)
        {
            super(wordProcessor);
        }

        @Override
        public ActionResult execute()
        {
            Document document = getCurrentDocument();
            document.cursorParagraph = 0;
            document.cursorWord = 0;
            document.cursorOffset = 0;
            queueAsyncRedraw();
            return SUCCEEDED;
        }
    }

    /* Represent Cmd.GotoEndOfDocument from navigate.lua. */
    public static class GotoEndOfDocumentAction extends AbstractEditorAction implements VoidAction
    {
        /* Pass the injected processor to the shared navigation action. */
        @Inject
        public GotoEndOfDocumentAction(WordProcessor wordProcessor)
        {
            super(wordProcessor);
        }

        @Override
        public ActionResult execute()
        {
            Document document = getCurrentDocument();
            document.cursorParagraph = document.paragraphs.size() - 1;
            endOfParagraph(document);
            queueAsyncRedraw();
            return SUCCEEDED;
        }
    }

    /* Represent Cmd.GotoPreviousParagraph from navigate.lua. */
    public static class GotoPreviousParagraphAction extends AbstractEditorAction implements VoidAction
    {
        /* Pass the injected processor to the shared navigation action. */
        @Inject
        public GotoPreviousParagraphAction(WordProcessor wordProcessor)
        {
            super(wordProcessor);
        }

        @Override
        public ActionResult execute()
        {
            Document document = getCurrentDocument();
            return moveParagraph(document, -1) ? SUCCEEDED : FAILED;
        }
    }

    /* Represent Cmd.GotoNextParagraph from navigate.lua. */
    public static class GotoNextParagraphAction extends AbstractEditorAction implements VoidAction
    {
        /* Pass the injected processor to the shared navigation action. */
        @Inject
        public GotoNextParagraphAction(WordProcessor wordProcessor)
        {
            super(wordProcessor);
        }

        @Override
        public ActionResult execute()
        {
            Document document = getCurrentDocument();
            return moveParagraph(document, 1) ? SUCCEEDED : FAILED;
        }
    }

    /* Represent Cmd.GotoPreviousParagraphW from navigate.lua. */
    public static class GotoPreviousParagraphWAction extends AbstractEditorAction implements VoidAction
    {
        /* Pass the injected processor to the shared navigation action. */
        @Inject
        public GotoPreviousParagraphWAction(WordProcessor wordProcessor)
        {
            super(wordProcessor);
        }

        @Override
        public ActionResult execute()
        {
            Document document = getCurrentDocument();
            return moveParagraph(document, -1) ? SUCCEEDED : FAILED;
        }
    }

    /* Represent Cmd.GotoNextParagraphW from navigate.lua. */
    public static class GotoNextParagraphWAction extends AbstractEditorAction implements VoidAction
    {
        /* Pass the injected processor to the shared navigation action. */
        @Inject
        public GotoNextParagraphWAction(WordProcessor wordProcessor)
        {
            super(wordProcessor);
        }

        @Override
        public ActionResult execute()
        {
            Document document = getCurrentDocument();
            return moveParagraph(document, 1) ? SUCCEEDED : FAILED;
        }
    }

    /* Represent Cmd.GotoPreviousWord from navigate.lua. */
    public static class GotoPreviousWordAction extends AbstractEditorAction implements VoidAction
    {
        /* Pass the injected processor to the shared navigation action. */
        @Inject
        public GotoPreviousWordAction(WordProcessor wordProcessor)
        {
            super(wordProcessor);
        }

        @Override
        public ActionResult execute()
        {
            Document document = getCurrentDocument();
            return moveWord(document, false, false) ? SUCCEEDED : FAILED;
        }
    }

    /* Represent Cmd.GotoNextWord from navigate.lua. */
    public static class GotoNextWordAction extends AbstractEditorAction implements VoidAction
    {
        /* Pass the injected processor to the shared navigation action. */
        @Inject
        public GotoNextWordAction(WordProcessor wordProcessor)
        {
            super(wordProcessor);
        }

        @Override
        public ActionResult execute()
        {
            Document document = getCurrentDocument();
            return moveWord(document, true, false) ? SUCCEEDED : FAILED;
        }
    }

    /* Represent Cmd.GotoPreviousWordW from navigate.lua. */
    public static class GotoPreviousWordWAction extends AbstractEditorAction implements VoidAction
    {
        /* Pass the injected processor to the shared navigation action. */
        @Inject
        public GotoPreviousWordWAction(WordProcessor wordProcessor)
        {
            super(wordProcessor);
        }

        @Override
        public ActionResult execute()
        {
            Document document = getCurrentDocument();
            return moveWord(document, false, true) ? SUCCEEDED : FAILED;
        }
    }

    /* Represent Cmd.GotoNextWordW from navigate.lua. */
    public static class GotoNextWordWAction extends AbstractEditorAction implements VoidAction
    {
        /* Pass the injected processor to the shared navigation action. */
        @Inject
        public GotoNextWordWAction(WordProcessor wordProcessor)
        {
            super(wordProcessor);
        }

        @Override
        public ActionResult execute()
        {
            Document document = getCurrentDocument();
            return moveWord(document, true, true) ? SUCCEEDED : FAILED;
        }
    }

    /* Represent Cmd.GotoPreviousChar from navigate.lua. */
    public static class GotoPreviousCharAction extends AbstractEditorAction implements VoidAction
    {
        /* Pass the injected processor to the shared navigation action. */
        @Inject
        public GotoPreviousCharAction(WordProcessor wordProcessor)
        {
            super(wordProcessor);
        }

        @Override
        public ActionResult execute()
        {
            Document document = getCurrentDocument();
            return moveCharacter(document, false) ? SUCCEEDED : FAILED;
        }
    }

    /* Represent Cmd.GotoNextChar from navigate.lua. */
    public static class GotoNextCharAction extends AbstractEditorAction implements VoidAction
    {
        /* Pass the injected processor to the shared navigation action. */
        @Inject
        public GotoNextCharAction(WordProcessor wordProcessor)
        {
            super(wordProcessor);
        }

        @Override
        public ActionResult execute()
        {
            Document document = getCurrentDocument();
            return moveCharacter(document, true) ? SUCCEEDED : FAILED;
        }
    }

    /* Represent Cmd.GotoPreviousCharW from navigate.lua. */
    public static class GotoPreviousCharWAction extends AbstractEditorAction implements VoidAction
    {
        /* Pass the injected processor to the shared navigation action. */
        @Inject
        public GotoPreviousCharWAction(WordProcessor wordProcessor)
        {
            super(wordProcessor);
        }

        @Override
        public ActionResult execute()
        {
            Document document = getCurrentDocument();
            return moveCharacterAcrossWords(document, false) ? SUCCEEDED : FAILED;
        }
    }

    /* Represent Cmd.GotoNextCharW from navigate.lua. */
    public static class GotoNextCharWAction extends AbstractEditorAction implements VoidAction
    {
        /* Pass the injected processor to the shared navigation action. */
        @Inject
        public GotoNextCharWAction(WordProcessor wordProcessor)
        {
            super(wordProcessor);
        }

        @Override
        public ActionResult execute()
        {
            Document document = getCurrentDocument();
            return moveCharacterAcrossWords(document, true) ? SUCCEEDED : FAILED;
        }
    }

    /* Share column mapping and movement across wrapped lines. */
    private abstract static class ViewportAction extends AbstractEditorAction
    {
        ViewportAction(WordProcessor wordProcessor)
        {
            super(wordProcessor);
        }

        /* Find the rightmost word which starts at or before the requested column. */
        protected ActionResult gotoX(Document document, int position)
        {
            var paragraph = paragraph(document);
            var layout = document.wrapParagraph(document.cursorParagraph, wordProcessor.getDocumentStyles());
            int lineNumber = layout.lineOfWord(document.cursorWord);
            if (lineNumber < 0)
                return FAILED;
            var line = layout
                    .lines()
                    .get(lineNumber);
            int column = Math.max(0, position - layout.getIndentOfLine(lineNumber));
            int index = line
                    .words()
                    .size() - 1;
            while (index > 0 && layout
                    .xs()
                    .get(line
                            .words()
                            .get(index)) > column)
                index--;

            /* Returns the offset into a string needed for a screen width. */
            int wordIndex = line
                    .words()
                    .get(index);
            String word = paragraph
                    .words()
                    .get(wordIndex);
            int remaining = Math.max(0,
                    column - layout
                            .xs()
                            .get(wordIndex));
            int offset = 0;
            while (offset < word.length() && remaining > 0)
            {
                int end = offset + Character.charCount(word.codePointAt(offset));
                int cells = wordProcessor
                        .screen()
                        .getStringWidth(word.substring(offset, end));
                if (cells > remaining)
                    break;
                remaining -= cells;
                offset = end;
            }
            document.cursorWord = wordIndex;
            document.cursorOffset = offset;
            queueAsyncRedraw();
            return FAILED; /* Lua returns false even when it successfully positions the cursor. */
        }

        /* Measure the cursor column from the start of the paper's text area. */
        private int cursorX(Document document, Paragraph.WrapData layout, int line)
        {
            if (line < 0)
                return 0;
            return layout.getIndentOfLine(line) + layout
                    .xs()
                    .get(document.cursorWord)
                    + wordProcessor
                    .screen()
                    .getStringWidth(word(document).substring(0, document.cursorOffset));
        }

        /* Keep the same column on the adjacent line or paragraph. */
        protected ActionResult moveLine(boolean forward)
        {
            var document = getCurrentDocument();
            var layout = document.wrapParagraph(document.cursorParagraph, wordProcessor.getDocumentStyles());
            int line = layout.lineOfWord(document.cursorWord);
            int x = cursorX(document, layout, line);
            int destination = line + (forward ? 1 : -1);
            if (line >= 0 && destination >= 0 && destination < layout
                    .lines()
                    .size())
            {
                var target = layout
                        .lines()
                        .get(destination);
                if (!target
                        .words()
                        .isEmpty())
                {
                    document.cursorWord = target.firstWord();
                    return gotoX(document, x);
                }
            }

            /* At the edge of the document, move to the start or end of its text. */
            if (!moveParagraph(document, forward ? 1 : -1))
            {
                if (forward && !paragraph(document)
                        .words()
                        .isEmpty())
                    endOfParagraph(document);
                else
                {
                    document.cursorWord = 0;
                    document.cursorOffset = 0;
                }
                return SUCCEEDED;
            }
            if (!forward && !paragraph(document)
                    .words()
                    .isEmpty())
                endOfParagraph(document);
            return gotoX(document, x);
        }

        /* Move to the displayed page boundary while keeping the cursor column. */
        protected ActionResult movePage(boolean forward)
        {
            var document = getCurrentDocument();
            int paragraph = forward ? document.bottomParagraph : document.topParagraph;
            int word = forward ? document.bottomWord : document.topWord;
            if (paragraph < 0 || paragraph >= document.paragraphs.size() || word < 0)
                return FAILED;

            var layout = document.wrapParagraph(document.cursorParagraph, wordProcessor.getDocumentStyles());
            int x = cursorX(document, layout, layout.lineOfWord(document.cursorWord));
            document.cursorParagraph = paragraph;
            document.cursorWord = clamp(paragraph(document)
                    .words()
                    .size() - 1, 0, word);
            document.cursorOffset = 0;
            return gotoX(document, x);
        }
    }

    /* Represent Cmd.GotoXPosition from navigate.lua. */
    public static class GotoXPositionAction extends ViewportAction
    {
        /* Pass the injected processor to the shared navigation action. */
        @Inject
        public GotoXPositionAction(WordProcessor wordProcessor)
        {
            super(wordProcessor);
        }

        public ActionResult execute(int position)
        {
            return gotoX(getCurrentDocument(), position);
        }
    }

    /* Represent Cmd.GotoXYPosition from navigate.lua. */
    public static class GotoXYPositionAction extends ViewportAction
    {
        /* Pass the injected processor to the shared navigation action. */
        @Inject
        public GotoXYPositionAction(WordProcessor wordProcessor)
        {
            super(wordProcessor);
        }

        public ActionResult execute(int x, int y)
        {
            var position = wordProcessor.getPositionOfLine(y);
            if (position == null)
                return FAILED;

            /* Use the paragraph and word recorded when this screen row was drawn. */
            var document = getCurrentDocument();
            if (position.paragraph() >= document.paragraphs.size())
                return FAILED;
            document.cursorParagraph = position.paragraph();
            document.cursorWord = clamp(paragraph(document)
                    .words()
                    .size() - 1, 0, position.word());
            document.cursorOffset = 0;
            return gotoX(document, x - position.x());
        }
    }

    /* Represent Cmd.GotoNextLine from navigate.lua. */
    public static class GotoNextLineAction extends ViewportAction implements VoidAction
    {
        /* Pass the injected processor to the shared navigation action. */
        @Inject
        public GotoNextLineAction(WordProcessor wordProcessor)
        {
            super(wordProcessor);
        }

        @Override
        public ActionResult execute()
        {
            return moveLine(true);
        }
    }

    /* Represent Cmd.GotoPreviousLine from navigate.lua. */
    public static class GotoPreviousLineAction extends ViewportAction implements VoidAction
    {
        /* Pass the injected processor to the shared navigation action. */
        @Inject
        public GotoPreviousLineAction(WordProcessor wordProcessor)
        {
            super(wordProcessor);
        }

        @Override
        public ActionResult execute()
        {
            return moveLine(false);
        }
    }

    /* Represent Cmd.GotoBeginningOfLine from navigate.lua. */
    public static class GotoBeginningOfLineAction extends ViewportAction implements VoidAction
    {
        /* Pass the injected processor to the shared navigation action. */
        @Inject
        public GotoBeginningOfLineAction(WordProcessor wordProcessor)
        {
            super(wordProcessor);
        }

        @Override
        public ActionResult execute()
        {
            return gotoX(getCurrentDocument(), 0);
        }
    }

    /* Represent Cmd.GotoEndOfLine from navigate.lua. */
    public static class GotoEndOfLineAction extends ViewportAction implements VoidAction
    {
        /* Pass the injected processor to the shared navigation action. */
        @Inject
        public GotoEndOfLineAction(WordProcessor wordProcessor)
        {
            super(wordProcessor);
        }

        @Override
        public ActionResult execute()
        {
            return gotoX(getCurrentDocument(),
                    wordProcessor
                            .screen()
                            .getScreenSize()[0]);
        }
    }

    /* Represent Cmd.GotoPreviousPage from navigate.lua. */
    public static class GotoPreviousPageAction extends ViewportAction implements VoidAction
    {
        /* Pass the injected processor to the shared navigation action. */
        @Inject
        public GotoPreviousPageAction(WordProcessor wordProcessor)
        {
            super(wordProcessor);
        }

        @Override
        public ActionResult execute()
        {
            return movePage(false);
        }
    }

    /* Represent Cmd.GotoNextPage from navigate.lua. */
    public static class GotoNextPageAction extends ViewportAction implements VoidAction
    {
        /* Pass the injected processor to the shared navigation action. */
        @Inject
        public GotoNextPageAction(WordProcessor wordProcessor)
        {
            super(wordProcessor);
        }

        @Override
        public ActionResult execute()
        {
            return movePage(true);
        }
    }
}
