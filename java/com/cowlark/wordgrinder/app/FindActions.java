/* © 2008 David Given.
 * WordGrinder is licensed under the MIT open source licence. See the COPYING
 * file in this distribution for the full text.
 */
package com.cowlark.wordgrinder.app;

import com.cowlark.wordgrinder.app.TypingActions.DeleteAction;
import com.cowlark.wordgrinder.app.TypingActions.InsertStringIntoWordAction;
import com.cowlark.wordgrinder.app.TypingActions.SplitCurrentWordAction;
import com.cowlark.wordgrinder.document.Document;
import com.cowlark.wordgrinder.document.DocumentSet;
import com.cowlark.wordgrinder.document.Position;
import com.cowlark.wordgrinder.eventbus.EventBus;
import com.cowlark.wordgrinder.settings.SmartQuotesDocumentSetSettings;
import com.cowlark.wordgrinder.ui.FailedActionException;
import com.cowlark.wordgrinder.ui.LabelWidget;
import com.cowlark.wordgrinder.ui.TextFieldWidget;
import com.cowlark.wordgrinder.ui.Ui;
import com.cowlark.wordgrinder.ui.VoidAction;
import com.cowlark.wordgrinder.ui.Widget;
import com.cowlark.wordgrinder.utils.Injector.Inject;
import org.jspecify.annotations.Nullable;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Commands for finding and replacing text in the current document.
 */
public final class FindActions
{
    /* Ask for literal search and replacement text, then find the first match. */
    public static class FindAction extends AbstractEditorAction implements VoidAction
    {
        private final Ui ui;

        @Inject
        public FindAction(WordProcessor wordProcessor, EventBus eventBus, Ui ui)
        {
            super(wordProcessor, eventBus);
            this.ui = ui;
        }

        @Override
        public void execute() throws FailedActionException
        {
            /* Lay out the two text fields as in Lua's FindAndReplaceDialogue. */
            TextFieldWidget find = new TextFieldWidget().setBounds(11, 1, -1, 2);
            TextFieldWidget replace = new TextFieldWidget().setBounds(11, 3, -1, 4);
            boolean confirmed = ui
                    .newForm()
                    .setTitle("Find and Replace")
                    .setHeight(5)
                    .setRedraw(this::redrawNow)
                    .setHelpText("RETURN to confirm, ESCAPE to cancel")
                    .onEnter(Widget.Action.CONFIRM)
                    .add(new LabelWidget()
                            .setBounds(1, 1, 10, 1)
                            .setValue("Find:"))
                    .add(new LabelWidget()
                            .setBounds(1, 3, 10, 3)
                            .setValue("Replace:"))
                    .add(find)
                    .add(replace)
                    .run();
            queueAsyncRedraw();
            if (!confirmed)
                throw new FailedActionException();
            execute(find.value, replace.value);
        }

        public void execute(String findText, String replaceText) throws FailedActionException
        {
            if (findText.isEmpty())
                throw new FailedActionException();

            /* Cache the compiled patterns until the query changes. */
            DocumentSet ds = getDocumentSet();
            ds.setFindText(findText);
            ds.setReplaceText(replaceText);
            new FindNextAction(wordProcessor, eventBus, ui).execute();
        }
    }

    /* Find the next occurrence and select it using offsets into the original styled words. */
    public static class FindNextAction extends AbstractEditorAction implements VoidAction
    {
        /* Match Lua's control bytes between visible characters. */
        private static final String CONTROLS = "[\\x00-\\x1f\\x7f]*";
        private final Ui ui;

        @Inject
        public FindNextAction(WordProcessor wordProcessor, EventBus eventBus, Ui ui)
        {
            super(wordProcessor, eventBus);
            this.ui = ui;
        }

        private static @Nullable Position matchRemaining(Document document, Position position, int end, List<Pattern> patterns)
        {
            for (int i = 1; i < patterns.size(); i++)
            {
                position = nextWord(document, position);
                if (position == null)
                    return null;
                Matcher match = patterns
                        .get(i)
                        .matcher(wordAt(document, position));
                if (!match.find())
                    return null;
                end = match.end();
            }
            return new Position(position.paragraph(), position.word(), end);
        }

        /* Advance within the document, stopping at its end. */
        private static @Nullable Position nextWord(Document document, Position position)
        {
            int paragraph = position.paragraph();
            int word = position.word() + 1;
            if (word < document.paragraphs
                    .get(paragraph)
                    .words()
                    .size())
                return new Position(paragraph, word, 0);
            if (paragraph + 1 < document.paragraphs.size())
                return new Position(paragraph + 1, 0, 0);
            return null;
        }

        private static String wordAt(Document document, Position position)
        {
            return document.paragraphs
                    .get(position.paragraph())
                    .words()
                    .get(position.word());
        }

        /* A straight quote in the query matches either configured smart quote as well. */
        private static void appendQuote(StringBuilder regex, String straight, String left, String right)
        {
            regex
                    .append("(?:")
                    .append(Pattern.quote(straight));
            if (!left.isEmpty())
                regex
                        .append('|')
                        .append(Pattern.quote(left));
            if (!right.isEmpty())
                regex
                        .append('|')
                        .append(Pattern.quote(right));
            regex.append(')');
        }

        @Override
        public void execute() throws FailedActionException
        {
            DocumentSet ds = getDocumentSet();
            String findText = ds.getFindText();
            if (findText == null)
                throw new FailedActionException();
            ui
                    .immediateMessage("Searching...");

            /* Get the compiled pattern for the text we're searching for. */
            if (ds.getFindPatterns() == null)
                ds.setFindPatterns(compilePatterns(findText));
            List<Pattern> patterns = ds.getFindPatterns();
            if (patterns.isEmpty())
            {
                wordProcessor.nonmodalMessage("Nothing to search for.");
                throw new FailedActionException();
            }

            /* Start at the current cursor position and loop until we reach its word again. */
            Document document = ds.getCurrentDocument();
            Position start = new Position(document.cursorParagraph, document.cursorWord, document.cursorOffset);
            Position position = start;
            do
            {
                Matcher first = patterns
                        .getFirst()
                        .matcher(wordAt(document, position));
                if (first.find(position.offset()))
                {
                    /* Check the remaining words in the pattern, including across paragraph boundaries. */
                    Position end = matchRemaining(document, position, first.end(), patterns);
                    if (end != null)
                    {
                        document.markParagraph = position.paragraph();
                        document.markWord = position.word();
                        document.markOffset = first.start();
                        document.cursorParagraph = end.paragraph();
                        document.cursorWord = end.word();
                        document.cursorOffset = end.offset();
                        wordProcessor.nonmodalMessage("Found.");
                        return;
                    }
                }

                /* A search wraps between candidates, while a phrase stops at the end of the document. */
                position = nextWord(document, position);
                if (position == null)
                    position = new Position(0, 0, 0);
            } while (position.paragraph() != start.paragraph() || position.word() != start.word());

            wordProcessor.nonmodalMessage("Not found.");
            throw new FailedActionException();
        }

        /* Compile one pattern per word so internal phrase boundaries match whole words. */
        private List<Pattern> compilePatterns(String findText)
        {
            DocumentSet ds = getDocumentSet();
            if (findText.isEmpty())
                return List.of();

            /* Split on individual whitespace characters to retain empty words, as in Lua. */
            String[] words = findText.split("\\s", -1);
            ArrayList<Pattern> patterns = new ArrayList<Pattern>();
            SmartQuotesDocumentSetSettings quotes = ds.getSettings().smartquotes;
            for (int word = 0; word < words.length; word++)
            {
                /* Anchor the start of each word after the first and the end of each word before the last. */
                StringBuilder regex = new StringBuilder();
                if (word > 0)
                    regex
                            .append("\\A")
                            .append(CONTROLS);

                /* Insert control skipping between literal characters and expand straight quotes. */
                String text = words[word];
                int offset = 0;
                while (offset < text.length())
                {
                    if (offset > 0)
                        regex.append(CONTROLS);
                    int character = text.codePointAt(offset);
                    int next = offset + Character.charCount(character);
                    String literal = text.substring(offset, next);
                    switch (character)
                    {
                        case '\'' -> appendQuote(regex, literal, quotes.leftsingle, quotes.rightsingle);
                        case '"' -> appendQuote(regex, literal, quotes.leftdouble, quotes.rightdouble);
                        default ->
                        {
                            /* Lua folds ASCII letters only. */
                            int lower = character | 0x20;
                            if (lower >= 'a' && lower <= 'z')
                                regex
                                        .append('[')
                                        .append((char) lower)
                                        .append((char) (lower - 0x20))
                                        .append(']');
                            else
                                regex.append(Pattern.quote(literal));
                        }
                    }
                    offset = next;
                }
                if (word + 1 < words.length)
                    regex
                            .append(CONTROLS)
                            .append("\\z");
                patterns.add(Pattern.compile(regex.toString()));
            }
            return patterns;
        }
    }

    /* Represent Cmd.ReplaceThenFind from navigate.lua. */
    public static class ReplaceThenFindAction extends AbstractEditorAction implements VoidAction
    {
        private final Ui ui;

        /* Pass the injected processor to the shared typing action. */
        @Inject
        public ReplaceThenFindAction(WordProcessor wordProcessor, EventBus eventBus, Ui ui)
        {
            super(wordProcessor, eventBus);
            this.ui = ui;
        }

        @Override
        public void execute() throws FailedActionException
        {
            /* Replace the marked text, then resume searching at the new cursor. */
            DocumentSet ds = getDocumentSet();
            if (ds.getCurrentDocument().markParagraph >= 0)
            {
                new DeleteAction(wordProcessor, eventBus).execute();
                /* Preserve empty words between consecutive spaces in the replacement. */
                String replaceText = ds.getReplaceText();
                if (replaceText != null && !replaceText.isEmpty())
                {
                    String[] words = replaceText.split("\\s", -1);
                    InsertStringIntoWordAction insert = new InsertStringIntoWordAction(wordProcessor, eventBus);
                    SplitCurrentWordAction split = new SplitCurrentWordAction(wordProcessor, eventBus);
                    for (int index = 0; index < words.length; index++)
                    {
                        if (index != 0)
                            split.execute();
                        insert.execute(words[index]);
                    }
                }
                wordProcessor.nonmodalMessage("Replaced text.");
            }
            new FindNextAction(wordProcessor, eventBus, ui).execute();
        }
    }
}
