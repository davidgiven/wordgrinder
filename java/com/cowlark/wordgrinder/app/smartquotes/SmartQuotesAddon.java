/* © 2015 David Given.
 * WordGrinder is licensed under the MIT open source licence. See COPYING.
 */
package com.cowlark.wordgrinder.app.smartquotes;

import com.cowlark.wordgrinder.app.AbstractEditorAction;
import com.cowlark.wordgrinder.app.WordProcessor;
import com.cowlark.wordgrinder.app.undo.UndoAddon;
import com.cowlark.wordgrinder.document.Document;
import com.cowlark.wordgrinder.document.DocumentSet;
import com.cowlark.wordgrinder.document.Paragraph;
import com.cowlark.wordgrinder.document.Position;
import com.cowlark.wordgrinder.eventbus.EventBus;
import com.cowlark.wordgrinder.eventbus.KeyTypedEvent;
import com.cowlark.wordgrinder.settings.SmartQuotesDocumentSetSettings;
import com.cowlark.wordgrinder.ui.CheckboxWidget;
import com.cowlark.wordgrinder.ui.FailedActionException;
import com.cowlark.wordgrinder.ui.LabelWidget;
import com.cowlark.wordgrinder.ui.TextFieldWidget;
import com.cowlark.wordgrinder.ui.Ui;
import com.cowlark.wordgrinder.ui.VoidAction;
import com.cowlark.wordgrinder.ui.Widget;
import com.cowlark.wordgrinder.utils.Injector.Inject;
import com.cowlark.wordgrinder.utils.Injector.Provider;
import java.util.ArrayList;

/**
 * Smart quotes for typed text and selections.
 */
public final class SmartQuotesAddon
{
    /* Process incoming key events before the editor inserts the text. */
    @Inject
    public SmartQuotesAddon(EventBus eventBus, Provider<WordProcessor> editor)
    {
        eventBus.addEventListener(KeyTypedEvent.class, event -> {
            DocumentSet ds = editor.get().getDocumentSet();
            SmartQuotesDocumentSetSettings settings = ds.addOns.smartquotes;
            if (!(event.value.equals("'") && settings.singlequotes)
                    && !(event.value.equals("\"") && settings.doublequotes))
                return;

            /* Opening quotes and inline style controls can precede another opening quote. */
            Document document = ds.current;
            Paragraph paragraph = document.paragraphs.get(document.cursorParagraph);
            if (settings.notinraw && paragraph
                    .style()
                    .equals("RAW"))
                return;
            String word = paragraph
                    .words()
                    .get(document.cursorWord);
            boolean opening = openingPrefixLength(word.substring(0, document.cursorOffset), settings)
                    == document.cursorOffset;
            event.value = quote(event.value.charAt(0), opening, settings);
        });
    }

    /* Find the prefix made up of controls and opening quote candidates. */
    private static int openingPrefixLength(String word, SmartQuotesDocumentSetSettings settings)
    {
        int i = 0;
        while (i < word.length())
        {
            char c = word.charAt(i);
            if (c == '\'' || c == '"' || Character.isISOControl(c))
                i++;
            else if (!settings.leftdouble.isEmpty() && word.startsWith(settings.leftdouble, i))
                i += settings.leftdouble.length();
            else if (!settings.leftsingle.isEmpty() && word.startsWith(settings.leftsingle, i))
                i += settings.leftsingle.length();
            else
                break;
        }
        return i;
    }

    private static String quote(char c, boolean opening, SmartQuotesDocumentSetSettings settings)
    {
        if (c == '\'')
            return opening ? settings.leftsingle : settings.rightsingle;
        return opening ? settings.leftdouble : settings.rightdouble;
    }

    /* Convert straight quotes while retaining the word's inline style controls. */
    private String smartquotify(String word, SmartQuotesDocumentSetSettings settings)
    {
        int prefix = openingPrefixLength(word, settings);
        StringBuilder converted = new StringBuilder();
        for (int i = 0; i < word.length(); i++)
        {
            char c = word.charAt(i);
            if (c == '\'' || c == '"')
                converted.append(quote(c, i < prefix, settings));
            else
                converted.append(c);
        }
        return converted.toString();
    }

    /* Undo any configured smart quotes using literal replacement. */
    public String unsmartquotify(String word, SmartQuotesDocumentSetSettings settings)
    {
        word = replaceQuote(word, settings.leftdouble, "\"");
        word = replaceQuote(word, settings.rightdouble, "\"");
        word = replaceQuote(word, settings.leftsingle, "'");
        return replaceQuote(word, settings.rightsingle, "'");
    }

    private static String replaceQuote(String word, String from, String to)
    {
        return from.isEmpty() ? word : word.replace(from, to);
    }

    /* Process the selection in place, retaining its paragraphs and surrounding text. */
    private abstract static class ConvertSelectionAction extends AbstractEditorAction implements VoidAction
    {
        private final boolean smart;
        private final UndoAddon undo;
        private final SmartQuotesAddon addon;

        protected ConvertSelectionAction(WordProcessor wordProcessor, EventBus eventBus, UndoAddon undo, SmartQuotesAddon addon, boolean smart)
        {
            super(wordProcessor, eventBus);
            this.smart = smart;
            this.undo = undo;
            this.addon = addon;
        }

        @Override
        public void execute() throws FailedActionException
        {
            DocumentSet ds = getDocumentSet();
            Document document = ds.current;
            if (document.markParagraph < 0)
                throw new FailedActionException();

            /* Order the selection endpoints and retain the final offset through replacements. */
            Position mark = new Position(document.markParagraph, document.markWord, document.markOffset);
            Position cursor = new Position(document.cursorParagraph, document.cursorWord, document.cursorOffset);
            boolean markFirst = mark.compareTo(cursor) <= 0;
            Position start = markFirst ? mark : cursor;
            Position end = markFirst ? cursor : mark;
            int endOffset = end.offset();
            SmartQuotesDocumentSetSettings settings = ds.addOns.smartquotes;
            boolean changed = false;
            for (int p = start.paragraph(); p <= end.paragraph(); p++)
            {
                /* Skip raw paragraphs when requested and convert only the selected portions. */
                Paragraph paragraph = document.paragraphs.get(p);
                if (settings.notinraw && paragraph
                        .style()
                        .equals("RAW"))
                    continue;
                int first = p == start.paragraph() ? start.word() : 0;
                int last = p == end.paragraph() ? end.word() : paragraph
                        .words()
                        .size() - 1;
                ArrayList<String> words = new ArrayList<>(paragraph.words());
                for (int w = first; w <= last; w++)
                {
                    String word = words.get(w);
                    int from = p == start.paragraph() && w == first ? start.offset() : 0;
                    boolean finalWord = p == end.paragraph() && w == last;
                    int to = finalWord ? end.offset() : word.length();
                    String selected = word.substring(from, to);
                    String converted = smart ? addon.smartquotify(selected, settings) : addon.unsmartquotify(selected, settings);
                    if (!selected.equals(converted))
                    {
                        if (!changed)
                            undo.checkpoint(document);
                        changed = true;
                        words.set(w, word.substring(0, from) + converted + word.substring(to));
                        if (finalWord)
                            endOffset = from + converted.length();
                    }
                }
                if (!words.equals(paragraph.words()))
                    document.paragraphs.set(p, paragraph.withWords(words));
            }

            /* Leave the cursor at the end of the converted text, as after Lua's paste. */
            document.cursorParagraph = end.paragraph();
            document.cursorWord = end.word();
            document.cursorOffset = endOffset;
            unsetMark(document);
            if (changed)
                textChanged();
            wordProcessor.nonmodalMessage(smart ? "Selection smartquotified." : "Selection unsmartquotified.");
        }
    }

    public static final class SmartquotifyAction extends ConvertSelectionAction
    {
        @Inject
        public SmartquotifyAction(WordProcessor wordProcessor, EventBus eventBus, UndoAddon undo, SmartQuotesAddon addon)
        {
            super(wordProcessor, eventBus, undo, addon, true);
        }
    }

    public static final class UnsmartquotifyAction extends ConvertSelectionAction
    {
        @Inject
        public UnsmartquotifyAction(WordProcessor wordProcessor, EventBus eventBus, UndoAddon undo, SmartQuotesAddon addon)
        {
            super(wordProcessor, eventBus, undo, addon, false);
        }
    }

    /* Configuration user interface. */
    public static final class ConfigureSmartQuotesAction extends AbstractEditorAction implements VoidAction
    {
        private final Ui ui;

        @Inject
        public ConfigureSmartQuotesAction(WordProcessor wordProcessor, EventBus eventBus, Ui ui)
        {
            super(wordProcessor, eventBus);
            this.ui = ui;
        }

        private static CheckboxWidget checkbox(int row, String label, boolean value)
        {
            return new CheckboxWidget()
                    .setBounds(1, row, -1, row)
                    .setLabel(label)
                    .setValue(value);
        }

        private static TextFieldWidget field(int x, int row, String value)
        {
            return new TextFieldWidget()
                    .setBounds(x, row, x + 5, row)
                    .setValue(value);
        }

        private static LabelWidget label(int x, int row, int right, String text)
        {
            return new LabelWidget()
                    .setBounds(x, row, right, row)
                    .setAlign(LabelWidget.Alignment.LEFT)
                    .setValue(text);
        }

        @Override
        public void execute() throws FailedActionException
        {
            /* Edit copies of the settings so cancelling the form leaves them intact. */
            DocumentSet ds = getDocumentSet();
            SmartQuotesDocumentSetSettings settings = ds.addOns.smartquotes;
            CheckboxWidget single = checkbox(1, "Convert single quotes while typing:", settings.singlequotes);
            CheckboxWidget doubles = checkbox(3, "Convert double quotes while typing:", settings.doublequotes);
            TextFieldWidget leftSingle = field(-16, 5, settings.leftsingle);
            TextFieldWidget rightSingle = field(-6, 5, settings.rightsingle);
            TextFieldWidget leftDouble = field(-16, 7, settings.leftdouble);
            TextFieldWidget rightDouble = field(-6, 7, settings.rightdouble);
            CheckboxWidget raw = checkbox(9, "Don't convert in RAW paragraphs:", settings.notinraw);

            /* Lay out the controls in Lua's tab order. */
            boolean confirmed = ui
                    .newForm()
                    .setTitle("Configure Smart Quotes")
                    .setHeight(13)
                    .setStretchy(false)
                    .setRedraw(this::redrawNow)
                    .setHelpText("SPACE to toggle, RETURN to confirm, ESCAPE to cancel")
                    .on("KEY_RETURN", Widget.Action.CONFIRM)
                    .on("KEY_ENTER", Widget.Action.CONFIRM)
                    .add(single)
                    .add(doubles)
                    .add(leftSingle)
                    .add(rightSingle)
                    .add(leftDouble)
                    .add(rightDouble)
                    .add(raw)
                    .add(label(1, 5, 32, "Text used for single quotes:"))
                    .add(label(-19, 5, -17, "L:"))
                    .add(label(-9, 5, -7, "R:"))
                    .add(label(1, 7, 32, "Text used for double quotes:"))
                    .add(label(-19, 7, -17, "L:"))
                    .add(label(-9, 7, -7, "R:"))
                    .add(label(1, 11, -1, "To apply to existing text, use Smartquotify selection.")
                            .setAlign(LabelWidget.Alignment.CENTRE))
                    .run();
            queueAsyncRedraw();
            if (!confirmed)
                throw new FailedActionException();

            /* Save the settings and invalidate the search patterns that use quote equivalents. */
            settings.singlequotes = single.value;
            settings.doublequotes = doubles.value;
            settings.leftsingle = leftSingle.value;
            settings.rightsingle = rightSingle.value;
            settings.leftdouble = leftDouble.value;
            settings.rightdouble = rightDouble.value;
            settings.notinraw = raw.value;
            ds.findPatterns = null;
            ds.touch();
        }
    }
}
