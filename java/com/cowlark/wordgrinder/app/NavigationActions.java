/* © 2008 David Given.
 * WordGrinder is licensed under the MIT open source licence. See the COPYING
 * file in this distribution for the full text.
 */
package com.cowlark.wordgrinder.app;

import com.cowlark.wordgrinder.document.Document;
import com.cowlark.wordgrinder.document.Paragraph;
import com.cowlark.wordgrinder.eventbus.EventBus;
import com.cowlark.wordgrinder.nativeinterface.Screen;
import com.cowlark.wordgrinder.ui.Command;
import com.cowlark.wordgrinder.ui.FailedActionException;
import com.cowlark.wordgrinder.ui.VoidAction;
import com.cowlark.wordgrinder.utils.Injector.Inject;

import static java.lang.Math.clamp;

public class NavigationActions
{
    /* Represent Cmd.GotoBeginningOfWord from navigate.lua. */
    public static class GotoBeginningOfWordAction extends AbstractEditorAction implements VoidAction
    {
        /* Pass the injected processor to the shared navigation action. */
        @Inject
        public GotoBeginningOfWordAction(WordProcessor wordProcessor, EventBus eventBus)
        {
            super(wordProcessor, eventBus);
        }

        @Override
        @Command
        public void execute()
        {
            Document document = getCurrentDocument();
            document.cursorOffset = 0;
            queueAsyncRedraw();
        }
    }

    /* Represent Cmd.GotoEndOfWord from navigate.lua. */
    public static class GotoEndOfWordAction extends AbstractEditorAction implements VoidAction
    {
        /* Pass the injected processor to the shared navigation action. */
        @Inject
        public GotoEndOfWordAction(WordProcessor wordProcessor, EventBus eventBus)
        {
            super(wordProcessor, eventBus);
        }

        @Override
        @Command
        public void execute()
        {
            Document document = getCurrentDocument();
            document.cursorOffset = word(document).length();
            queueAsyncRedraw();
        }
    }

    /* Represent Cmd.GotoBeginningOfParagraph from navigate.lua. */
    public static class GotoBeginningOfParagraphAction extends AbstractEditorAction implements VoidAction
    {
        /* Pass the injected processor to the shared navigation action. */
        @Inject
        public GotoBeginningOfParagraphAction(WordProcessor wordProcessor, EventBus eventBus)
        {
            super(wordProcessor, eventBus);
        }

        @Override
        @Command
        public void execute()
        {
            Document document = getCurrentDocument();
            document.cursorWord = 0;
            document.cursorOffset = 0;
            queueAsyncRedraw();
        }
    }

    /* Represent Cmd.GotoEndOfParagraph from navigate.lua. */
    public static class GotoEndOfParagraphAction extends AbstractEditorAction implements VoidAction
    {
        /* Pass the injected processor to the shared navigation action. */
        @Inject
        public GotoEndOfParagraphAction(WordProcessor wordProcessor, EventBus eventBus)
        {
            super(wordProcessor, eventBus);
        }

        @Override
        @Command
        public void execute()
        {
            Document document = getCurrentDocument();
            endOfParagraph(document);
            queueAsyncRedraw();
        }
    }

    /* Represent Cmd.GotoBeginningOfDocument from navigate.lua. */
    public static class GotoBeginningOfDocumentAction extends AbstractEditorAction implements VoidAction
    {
        /* Pass the injected processor to the shared navigation action. */
        @Inject
        public GotoBeginningOfDocumentAction(WordProcessor wordProcessor, EventBus eventBus)
        {
            super(wordProcessor, eventBus);
        }

        @Override
        @Command
        public void execute()
        {
            Document document = getCurrentDocument();
            document.cursorParagraph = 0;
            document.cursorWord = 0;
            document.cursorOffset = 0;
            queueAsyncRedraw();
        }
    }

    /* Represent Cmd.GotoEndOfDocument from navigate.lua. */
    public static class GotoEndOfDocumentAction extends AbstractEditorAction implements VoidAction
    {
        /* Pass the injected processor to the shared navigation action. */
        @Inject
        public GotoEndOfDocumentAction(WordProcessor wordProcessor, EventBus eventBus)
        {
            super(wordProcessor, eventBus);
        }

        @Override
        @Command
        public void execute()
        {
            Document document = getCurrentDocument();
            document.cursorParagraph = document.paragraphs.size() - 1;
            endOfParagraph(document);
            queueAsyncRedraw();
        }
    }

    /* Represent Cmd.GotoPreviousParagraph from navigate.lua. */
    public static class GotoPreviousParagraphAction extends AbstractEditorAction implements VoidAction
    {
        /* Pass the injected processor to the shared navigation action. */
        @Inject
        public GotoPreviousParagraphAction(WordProcessor wordProcessor, EventBus eventBus)
        {
            super(wordProcessor, eventBus);
        }

        @Override
        @Command
        public void execute() throws FailedActionException
        {
            Document document = getCurrentDocument();
            if (!moveParagraph(document, -1))
                throw new FailedActionException();
        }
    }

    /* Represent Cmd.GotoNextParagraph from navigate.lua. */
    public static class GotoNextParagraphAction extends AbstractEditorAction implements VoidAction
    {
        /* Pass the injected processor to the shared navigation action. */
        @Inject
        public GotoNextParagraphAction(WordProcessor wordProcessor, EventBus eventBus)
        {
            super(wordProcessor, eventBus);
        }

        @Override
        @Command
        public void execute() throws FailedActionException
        {
            Document document = getCurrentDocument();
            if (!moveParagraph(document, 1))
                throw new FailedActionException();
        }
    }

    /* Represent Cmd.GotoPreviousParagraphW from navigate.lua. */
    public static class GotoPreviousParagraphWAction extends AbstractEditorAction implements VoidAction
    {
        /* Pass the injected processor to the shared navigation action. */
        @Inject
        public GotoPreviousParagraphWAction(WordProcessor wordProcessor, EventBus eventBus)
        {
            super(wordProcessor, eventBus);
        }

        @Override
        @Command
        public void execute() throws FailedActionException
        {
            Document document = getCurrentDocument();
            if (!moveParagraph(document, -1))
                throw new FailedActionException();
        }
    }

    /* Represent Cmd.GotoNextParagraphW from navigate.lua. */
    public static class GotoNextParagraphWAction extends AbstractEditorAction implements VoidAction
    {
        /* Pass the injected processor to the shared navigation action. */
        @Inject
        public GotoNextParagraphWAction(WordProcessor wordProcessor, EventBus eventBus)
        {
            super(wordProcessor, eventBus);
        }

        @Override
        @Command
        public void execute() throws FailedActionException
        {
            Document document = getCurrentDocument();
            if (!moveParagraph(document, 1))
                throw new FailedActionException();
        }
    }

    /* Represent Cmd.GotoPreviousWord from navigate.lua. */
    public static class GotoPreviousWordAction extends AbstractEditorAction implements VoidAction
    {
        /* Pass the injected processor to the shared navigation action. */
        @Inject
        public GotoPreviousWordAction(WordProcessor wordProcessor, EventBus eventBus)
        {
            super(wordProcessor, eventBus);
        }

        @Override
        @Command
        public void execute() throws FailedActionException
        {
            Document document = getCurrentDocument();
            if (!moveWord(document, false, false))
                throw new FailedActionException();
        }
    }

    /* Represent Cmd.GotoNextWord from navigate.lua. */
    public static class GotoNextWordAction extends AbstractEditorAction implements VoidAction
    {
        /* Pass the injected processor to the shared navigation action. */
        @Inject
        public GotoNextWordAction(WordProcessor wordProcessor, EventBus eventBus)
        {
            super(wordProcessor, eventBus);
        }

        @Override
        @Command
        public void execute() throws FailedActionException
        {
            Document document = getCurrentDocument();
            if (!moveWord(document, true, false))
                throw new FailedActionException();
        }
    }

    /* Represent Cmd.GotoPreviousWordW from navigate.lua. */
    public static class GotoPreviousWordWAction extends AbstractEditorAction implements VoidAction
    {
        /* Pass the injected processor to the shared navigation action. */
        @Inject
        public GotoPreviousWordWAction(WordProcessor wordProcessor, EventBus eventBus)
        {
            super(wordProcessor, eventBus);
        }

        @Override
        @Command
        public void execute() throws FailedActionException
        {
            Document document = getCurrentDocument();
            if (!moveWord(document, false, true))
                throw new FailedActionException();
        }
    }

    /* Represent Cmd.GotoNextWordW from navigate.lua. */
    public static class GotoNextWordWAction extends AbstractEditorAction implements VoidAction
    {
        /* Pass the injected processor to the shared navigation action. */
        @Inject
        public GotoNextWordWAction(WordProcessor wordProcessor, EventBus eventBus)
        {
            super(wordProcessor, eventBus);
        }

        @Override
        @Command
        public void execute() throws FailedActionException
        {
            Document document = getCurrentDocument();
            if (!moveWord(document, true, true))
                throw new FailedActionException();
        }
    }

    /* Represent Cmd.GotoPreviousChar from navigate.lua. */
    public static class GotoPreviousCharAction extends AbstractEditorAction implements VoidAction
    {
        /* Pass the injected processor to the shared navigation action. */
        @Inject
        public GotoPreviousCharAction(WordProcessor wordProcessor, EventBus eventBus)
        {
            super(wordProcessor, eventBus);
        }

        @Override
        @Command
        public void execute() throws FailedActionException
        {
            Document document = getCurrentDocument();
            if (!moveCharacter(document, false))
                throw new FailedActionException();
        }
    }

    /* Represent Cmd.GotoNextChar from navigate.lua. */
    public static class GotoNextCharAction extends AbstractEditorAction implements VoidAction
    {
        /* Pass the injected processor to the shared navigation action. */
        @Inject
        public GotoNextCharAction(WordProcessor wordProcessor, EventBus eventBus)
        {
            super(wordProcessor, eventBus);
        }

        @Override
        @Command
        public void execute() throws FailedActionException
        {
            Document document = getCurrentDocument();
            if (!moveCharacter(document, true))
                throw new FailedActionException();
        }
    }

    /* Represent Cmd.GotoPreviousCharW from navigate.lua. */
    public static class GotoPreviousCharWAction extends AbstractEditorAction implements VoidAction
    {
        /* Pass the injected processor to the shared navigation action. */
        @Inject
        public GotoPreviousCharWAction(WordProcessor wordProcessor, EventBus eventBus)
        {
            super(wordProcessor, eventBus);
        }

        @Override
        @Command
        public void execute() throws FailedActionException
        {
            Document document = getCurrentDocument();
            if (!moveCharacterAcrossWords(document, false))
                throw new FailedActionException();
        }
    }

    /* Represent Cmd.GotoNextCharW from navigate.lua. */
    public static class GotoNextCharWAction extends AbstractEditorAction implements VoidAction
    {
        /* Pass the injected processor to the shared navigation action. */
        @Inject
        public GotoNextCharWAction(WordProcessor wordProcessor, EventBus eventBus)
        {
            super(wordProcessor, eventBus);
        }

        @Override
        @Command
        public void execute() throws FailedActionException
        {
            Document document = getCurrentDocument();
            if (!moveCharacterAcrossWords(document, true))
                throw new FailedActionException();
        }
    }

    /* Share column mapping and movement across wrapped lines. */
    private abstract static class ViewportAction extends AbstractEditorAction
    {
        protected final Screen screen;

        ViewportAction(WordProcessor wordProcessor, EventBus eventBus, Screen screen)
        {
            super(wordProcessor, eventBus);
            this.screen = screen;
        }

        /* Find the rightmost word which starts at or before the requested column. */
        protected void gotoX(Document document, int position) throws FailedActionException
        {
            Paragraph paragraph = paragraph(document);
            Paragraph.WrapData layout = document.wrapParagraph(document.cursorParagraph,
                    wordProcessor.getDocumentStyles());
            int lineNumber = layout.lineOfWord(document.cursorWord);
            if (lineNumber < 0)
                throw new FailedActionException();
            Paragraph.Line line = layout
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
                int cells = screen
                        .getStringWidth(word.substring(offset, end));
                if (cells > remaining)
                    break;
                remaining -= cells;
                offset = end;
            }
            document.cursorWord = wordIndex;
            document.cursorOffset = offset;
            queueAsyncRedraw();
        }

        /* Measure the cursor column from the start of the paper's text area. */
        private int cursorX(Document document, Paragraph.WrapData layout, int line)
        {
            if (line < 0)
                return 0;
            return layout.getIndentOfLine(line) + layout
                    .xs()
                    .get(document.cursorWord)
                    + screen
                    .getStringWidth(word(document).substring(0, document.cursorOffset));
        }

        /* Keep the same column on the adjacent line or paragraph. */
        protected void moveLine(boolean forward) throws FailedActionException
        {
            Document document = getCurrentDocument();
            Paragraph.WrapData layout = document.wrapParagraph(document.cursorParagraph,
                    wordProcessor.getDocumentStyles());
            int line = layout.lineOfWord(document.cursorWord);
            int x = cursorX(document, layout, line);
            int destination = line + (forward ? 1 : -1);
            if (line >= 0 && destination >= 0 && destination < layout
                    .lines()
                    .size())
            {
                Paragraph.Line target = layout
                        .lines()
                        .get(destination);
                if (!target
                        .words()
                        .isEmpty())
                {
                    document.cursorWord = target.firstWord();
                    gotoX(document, x);
                    return;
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
                return;
            }
            if (!forward && !paragraph(document)
                    .words()
                    .isEmpty())
                endOfParagraph(document);
            gotoX(document, x);
        }

        /* Move to the displayed page boundary while keeping the cursor column. */
        protected void movePage(boolean forward) throws FailedActionException
        {
            Document document = getCurrentDocument();
            int paragraph = forward ? document.bottomParagraph : document.topParagraph;
            int word = forward ? document.bottomWord : document.topWord;
            if (paragraph < 0 || paragraph >= document.paragraphs.size() || word < 0)
                throw new FailedActionException();

            Paragraph.WrapData layout = document.wrapParagraph(document.cursorParagraph,
                    wordProcessor.getDocumentStyles());
            int x = cursorX(document, layout, layout.lineOfWord(document.cursorWord));
            document.cursorParagraph = paragraph;
            document.cursorWord = clamp(paragraph(document)
                    .words()
                    .size() - 1, 0, word);
            document.cursorOffset = 0;
            gotoX(document, x);
        }
    }

    /* Represent Cmd.GotoXPosition from navigate.lua. */
    public static class GotoXPositionAction extends ViewportAction
    {
        /* Pass the injected processor to the shared navigation action. */
        @Inject
        public GotoXPositionAction(WordProcessor wordProcessor, EventBus eventBus, Screen screen)
        {
            super(wordProcessor, eventBus, screen);
        }

        @Command
        public void execute(int position) throws FailedActionException
        {
            gotoX(getCurrentDocument(), position);
        }
    }

    /* Represent Cmd.GotoXYPosition from navigate.lua. */
    public static class GotoXYPositionAction extends ViewportAction
    {
        /* Pass the injected processor to the shared navigation action. */
        @Inject
        public GotoXYPositionAction(WordProcessor wordProcessor, EventBus eventBus, Screen screen)
        {
            super(wordProcessor, eventBus, screen);
        }

        @Command
        public void execute(int x, int y) throws FailedActionException
        {
            RedrawScreenAction.LinePosition position = wordProcessor.getPositionOfLine(y);
            if (position == null)
                throw new FailedActionException();

            /* Use the paragraph and word recorded when this screen row was drawn. */
            Document document = getCurrentDocument();
            if (position.paragraph() >= document.paragraphs.size())
                throw new FailedActionException();
            document.cursorParagraph = position.paragraph();
            document.cursorWord = clamp(paragraph(document)
                    .words()
                    .size() - 1, 0, position.word());
            document.cursorOffset = 0;
            gotoX(document, x - position.x());
        }
    }

    /* Represent Cmd.GotoNextLine from navigate.lua. */
    public static class GotoNextLineAction extends ViewportAction implements VoidAction
    {
        /* Pass the injected processor to the shared navigation action. */
        @Inject
        public GotoNextLineAction(WordProcessor wordProcessor, EventBus eventBus, Screen screen)
        {
            super(wordProcessor, eventBus, screen);
        }

        @Override
        @Command
        public void execute() throws FailedActionException
        {
            moveLine(true);
        }
    }

    /* Represent Cmd.GotoPreviousLine from navigate.lua. */
    public static class GotoPreviousLineAction extends ViewportAction implements VoidAction
    {
        /* Pass the injected processor to the shared navigation action. */
        @Inject
        public GotoPreviousLineAction(WordProcessor wordProcessor, EventBus eventBus, Screen screen)
        {
            super(wordProcessor, eventBus, screen);
        }

        @Override
        @Command
        public void execute() throws FailedActionException
        {
            moveLine(false);
        }
    }

    /* Represent Cmd.GotoBeginningOfLine from navigate.lua. */
    public static class GotoBeginningOfLineAction extends ViewportAction implements VoidAction
    {
        /* Pass the injected processor to the shared navigation action. */
        @Inject
        public GotoBeginningOfLineAction(WordProcessor wordProcessor, EventBus eventBus, Screen screen)
        {
            super(wordProcessor, eventBus, screen);
        }

        @Override
        @Command
        public void execute() throws FailedActionException
        {
            gotoX(getCurrentDocument(), 0);
        }
    }

    /* Represent Cmd.GotoEndOfLine from navigate.lua. */
    public static class GotoEndOfLineAction extends ViewportAction implements VoidAction
    {
        /* Pass the injected processor to the shared navigation action. */
        @Inject
        public GotoEndOfLineAction(WordProcessor wordProcessor, EventBus eventBus, Screen screen)
        {
            super(wordProcessor, eventBus, screen);
        }

        @Override
        @Command
        public void execute() throws FailedActionException
        {
            gotoX(getCurrentDocument(),
                    screen
                            .getScreenSize()[0]);
        }
    }

    /* Represent Cmd.GotoPreviousPage from navigate.lua. */
    public static class GotoPreviousPageAction extends ViewportAction implements VoidAction
    {
        /* Pass the injected processor to the shared navigation action. */
        @Inject
        public GotoPreviousPageAction(WordProcessor wordProcessor, EventBus eventBus, Screen screen)
        {
            super(wordProcessor, eventBus, screen);
        }

        @Override
        @Command
        public void execute() throws FailedActionException
        {
            movePage(false);
        }
    }

    /* Represent Cmd.GotoNextPage from navigate.lua. */
    public static class GotoNextPageAction extends ViewportAction implements VoidAction
    {
        /* Pass the injected processor to the shared navigation action. */
        @Inject
        public GotoNextPageAction(WordProcessor wordProcessor, EventBus eventBus, Screen screen)
        {
            super(wordProcessor, eventBus, screen);
        }

        @Override
        @Command
        public void execute() throws FailedActionException
        {
            movePage(true);
        }
    }
}
