/* © 2008 David Given.
 * WordGrinder is licensed under the MIT open source licence. See the COPYING
 * file in this distribution for the full text.
 */
package com.cowlark.wordgrinder.app;

import com.cowlark.wordgrinder.app.TypingActions.DeleteAction;
import com.cowlark.wordgrinder.app.TypingActions.InsertStringIntoWordAction;
import com.cowlark.wordgrinder.app.TypingActions.SplitCurrentWordAction;
import com.cowlark.wordgrinder.document.Document;
import com.cowlark.wordgrinder.document.Position;
import com.cowlark.wordgrinder.ui.Action;
import com.cowlark.wordgrinder.ui.LabelWidget;
import com.cowlark.wordgrinder.ui.TextFieldWidget;
import com.cowlark.wordgrinder.ui.VoidAction;
import com.cowlark.wordgrinder.ui.Widget;
import com.cowlark.wordgrinder.utils.Injector.Inject;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;

import static com.cowlark.wordgrinder.ui.Action.ActionResult.FAILED;
import static com.cowlark.wordgrinder.ui.Action.ActionResult.SUCCEEDED;

/**
 * Commands for finding and replacing text in the current document.
 */
public final class FindActions
{
    /* Ask for literal search and replacement text, then find the first match. */
    public static class FindAction extends EditorAction implements VoidAction
    {
        @Inject
        public FindAction(WordProcessor wordProcessor)
        {
            super(wordProcessor);
        }

        @Override
        public ActionResult execute()
        {
            /* Lay out the two text fields as in Lua's FindAndReplaceDialogue. */
            var find = new TextFieldWidget().setBounds(11, 1, -1, 2);
            var replace = new TextFieldWidget().setBounds(11, 3, -1, 4);
            boolean confirmed = wordProcessor
                    .ui()
                    .newForm()
                    .setTitle("Find and Replace")
                    .setHeight(5)
                    .setRedraw(() -> Action
                            .of(RedrawScreenAction.class)
                            .execute())
                    .setHelpText("RETURN to confirm, ESCAPE to cancel")
                    .on("KEY_RETURN", Widget.Action.CONFIRM)
                    .on("KEY_ENTER", Widget.Action.CONFIRM)
                    .add(new LabelWidget()
                            .setBounds(1, 1, 10, 1)
                            .setValue("Find:"))
                    .add(new LabelWidget()
                            .setBounds(1, 3, 10, 3)
                            .setValue("Replace:"))
                    .add(find)
                    .add(replace)
                    .run();
            wordProcessor.queueRedraw();
            return confirmed ? execute(find.value, replace.value) : FAILED;
        }

        public ActionResult execute(String findText, String replaceText)
        {
            if (findText.isEmpty())
                return FAILED;

            /* Cache the compiled patterns until the query changes. */
            var ds = getDocumentSet();
            ds.findText = findText;
            ds.replaceText = replaceText;
            ds.findPatterns = null;
            return new FindNextAction(wordProcessor).execute();
        }
    }

    /* Find the next occurrence and select it using offsets into the original styled words. */
    public static class FindNextAction extends EditorAction implements VoidAction
    {
        /* Match Lua's control bytes between visible characters. */
        private static final String CONTROLS = "[\\x00-\\x1f\\x7f]*";

        @Inject
        public FindNextAction(WordProcessor wordProcessor)
        {
            super(wordProcessor);
        }

        @Override
        public ActionResult execute()
        {
            var ds = getDocumentSet();
            if (ds.findText == null)
                return FAILED;
            wordProcessor
                    .ui()
                    .immediateMessage("Searching...");

            /* Get the compiled pattern for the text we're searching for. */
            if (ds.findPatterns == null)
                ds.findPatterns = compilePatterns();
            var patterns = ds.findPatterns;
            if (patterns.isEmpty())
            {
                wordProcessor.nonmodalMessage("Nothing to search for.");
                return FAILED;
            }

            /* Start at the current cursor position and loop until we reach its word again. */
            var document = ds.current;
            var start = new Position(document.cursorParagraph, document.cursorWord, document.cursorOffset);
            var position = start;
            do
            {
                var first = patterns
                        .getFirst()
                        .matcher(wordAt(document, position));
                if (first.find(position.offset()))
                {
                    /* Check the remaining words in the pattern, including across paragraph boundaries. */
                    var end = matchRemaining(document, position, first.end(), patterns);
                    if (end != null)
                    {
                        document.markParagraph = position.paragraph();
                        document.markWord = position.word();
                        document.markOffset = first.start();
                        document.cursorParagraph = end.paragraph();
                        document.cursorWord = end.word();
                        document.cursorOffset = end.offset();
                        wordProcessor.nonmodalMessage("Found.");
                        return SUCCEEDED;
                    }
                }

                /* A search wraps between candidates, while a phrase stops at the end of the document. */
                position = nextWord(document, position);
                if (position == null)
                    position = new Position(0, 0, 0);
            } while (position.paragraph() != start.paragraph() || position.word() != start.word());

            wordProcessor.nonmodalMessage("Not found.");
            return FAILED;
        }

        private static @Nullable Position matchRemaining(Document document, Position position, int end, List<Pattern> patterns)
        {
            for (int i = 1; i < patterns.size(); i++)
            {
                position = nextWord(document, position);
                if (position == null)
                    return null;
                var match = patterns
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

        /* Compile one pattern per word so internal phrase boundaries match whole words. */
        private List<Pattern> compilePatterns()
        {
            var ds = getDocumentSet();
            if (ds.findText.isEmpty())
                return List.of();

            /* Split on individual whitespace characters to retain empty words, as in Lua. */
            String[] words = ds.findText.split("\\s", -1);
            var patterns = new ArrayList<Pattern>();
            var quotes = ds.addOns.smartquotes;
            for (int word = 0; word < words.length; word++)
            {
                /* Anchor the start of each word after the first and the end of each word before the last. */
                var regex = new StringBuilder();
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
    }

    /* Represent Cmd.ReplaceThenFind from navigate.lua. */
    public static class ReplaceThenFindAction extends EditorAction implements VoidAction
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
            /* Replace the marked text, then resume searching at the new cursor. */
            var ds = getDocumentSet();
            if (ds.current.markParagraph >= 0)
            {
                if (new DeleteAction(wordProcessor).execute() != SUCCEEDED)
                    return FAILED;
                /* Preserve empty words between consecutive spaces in the replacement. */
                if (ds.replaceText != null && !ds.replaceText.isEmpty())
                {
                    String[] words = ds.replaceText.split("\\s", -1);
                    var insert = new InsertStringIntoWordAction(wordProcessor);
                    var split = new SplitCurrentWordAction(wordProcessor);
                    for (int index = 0; index < words.length; index++)
                    {
                        if (index != 0 && split.execute() != SUCCEEDED)
                            return FAILED;
                        if (insert.execute(words[index]) != SUCCEEDED)
                            return FAILED;
                    }
                }
                wordProcessor.nonmodalMessage("Replaced text.");
            }
            return new FindNextAction(wordProcessor).execute();
        }
    }
}
