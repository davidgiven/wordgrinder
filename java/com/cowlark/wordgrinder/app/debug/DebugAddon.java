/* © 2015 David Given.
 * WordGrinder is licensed under the MIT open source licence. See COPYING.
 */
package com.cowlark.wordgrinder.app.debug;

import com.cowlark.wordgrinder.app.AbstractEditorAction;
import com.cowlark.wordgrinder.app.WordProcessor;
import com.cowlark.wordgrinder.document.Document;
import com.cowlark.wordgrinder.eventbus.BuildStatusBarEvent;
import com.cowlark.wordgrinder.eventbus.EventBus;
import com.cowlark.wordgrinder.nativeinterface.System;
import com.cowlark.wordgrinder.settings.DebugGlobalSettings;
import com.cowlark.wordgrinder.settings.GlobalSettings;
import com.cowlark.wordgrinder.ui.CheckboxWidget;
import com.cowlark.wordgrinder.ui.FailedActionException;
import com.cowlark.wordgrinder.ui.LabelWidget;
import com.cowlark.wordgrinder.ui.Ui;
import com.cowlark.wordgrinder.ui.VoidAction;
import com.cowlark.wordgrinder.ui.Widget;
import com.cowlark.wordgrinder.utils.Injector.Inject;
import com.cowlark.wordgrinder.utils.Injector.Provider;
import com.google.common.collect.ImmutableList;
import java.io.IOException;

/**
 * Debugging options from debug.lua.
 */
public final class DebugAddon
{
    /* Build the status bar. */
    @Inject
    public DebugAddon(EventBus eventBus, Provider<WordProcessor> editor, GlobalSettings globalSettings)
    {
        eventBus.addEventListener(BuildStatusBarEvent.class, event -> {
            DebugGlobalSettings settings = globalSettings.debug;
            /* Report the current usage of the managed heap in kilobytes. */
            if (settings.memory)
            {
                Runtime runtime = Runtime.getRuntime();
                long kilobytes = (runtime.totalMemory() - runtime.freeMemory()) / 1024;
                event.fields.add(new BuildStatusBarEvent.Field(50, kilobytes + "kB"));
            }
            if (!settings.location && !settings.currentword)
                return;

            /* Read the current word, including its inline style markers. */
            Document document = editor.get().getCurrentDocument();
            ImmutableList<String> words = document.paragraphs
                    .get(document.cursorParagraph)
                    .words();
            String word = words.get(document.cursorWord);
            if (settings.location)
            {
                /* Show the editor's zero-based cursor coordinates and UTF-16 word length. */
                String location = document.cursorParagraph + "." + document.cursorWord
                        + "." + document.cursorOffset + " / " + document.paragraphs.size()
                        + "." + words.size() + "." + word.length();
                event.fields.add(new BuildStatusBarEvent.Field(50, location));
            }
            if (settings.currentword)
                event.fields.add(new BuildStatusBarEvent.Field(50, formatWord(word)));
        });
    }

    /* Show the word as a Java string literal, including its inline style markers. */
    private static String formatWord(String word)
    {
        StringBuilder text = new StringBuilder().append('"');
        for (int i = 0; i < word.length(); i++)
        {
            char character = word.charAt(i);
            switch (character)
            {
                case '\b' -> text.append("\\b");
                case '\t' -> text.append("\\t");
                case '\n' -> text.append("\\n");
                case '\f' -> text.append("\\f");
                case '\r' -> text.append("\\r");
                case '\\', '"' -> text
                        .append('\\')
                        .append(character);
                default ->
                {
                    /* Other ISO controls fit in the low byte of a Unicode escape. */
                    if (Character.isISOControl(character))
                        text
                                .append("\\u00")
                                .append(Character.forDigit(character >> 4, 16))
                                .append(Character.forDigit(character & 15, 16));
                    else
                        text.append(character);
                }
            }
        }
        return text
                .append('"')
                .toString();
    }

    /* Configuration user interface. */
    public static final class ConfigureDebugAction implements VoidAction
    {
        private final GlobalSettings settings;
        private final System system;
        private final Ui ui;
        private final EventBus eventBus;

        @Inject
        public ConfigureDebugAction(GlobalSettings settings, System system, Ui ui, EventBus eventBus)
        {
            this.settings = settings;
            this.system = system;
            this.ui = ui;
            this.eventBus = eventBus;
        }

        /* Position each checkbox on its own row. */
        private static CheckboxWidget checkbox(int row, String label, boolean value)
        {
            return new CheckboxWidget()
                    .setBounds(1, row, -1, row)
                    .setLabel(label)
                    .setValue(value);
        }

        @Override
        public void execute() throws FailedActionException
        {
            /* Copy the settings into the checkboxes so cancellation leaves them intact. */
            DebugGlobalSettings debug = settings.debug;
            CheckboxWidget memory = checkbox(3, "Show memory usage on status bar", debug.memory);
            CheckboxWidget location = checkbox(5, "Show detailed location on status bar", debug.location);
            CheckboxWidget currentWord = checkbox(7, "Show word representation on status bar", debug.currentword);
            Runnable redraw = () -> AbstractEditorAction.redrawNow(eventBus);
            boolean confirmed = ui
                    .newForm()
                    .setTitle("Configure Debugging Options")
                    .setHeight(9)
                    .setStretchy(false)
                    .setRedraw(redraw)
                    .setHelpText("SPACE to toggle, RETURN to confirm, ESCAPE to cancel")
                    .on("KEY_RETURN", Widget.Action.CONFIRM)
                    .on("KEY_ENTER", Widget.Action.CONFIRM)
                    .add(new LabelWidget()
                            .setBounds(1, 1, -1, 1)
                            .setAlign(LabelWidget.Alignment.CENTRE)
                            .setValue("None of these options are of any interest to normal users."))
                    .add(memory)
                    .add(location)
                    .add(currentWord)
                    .run();

            /* Apply the confirmed options and persist them for the next run. */
            if (confirmed)
            {
                debug.memory = memory.value;
                debug.location = location.value;
                debug.currentword = currentWord.value;
                try
                {
                    settings.saveGlobalSettings(system.getConfigDirectory());
                }
                catch (IOException | IllegalArgumentException e)
                {
                    ui.showModalMessage("Settings could not be saved", e.getMessage(), redraw);
                    confirmed = false;
                }
            }
            AbstractEditorAction.queueAsyncRedraw(eventBus);
            if (!confirmed)
                throw new FailedActionException();
        }
    }
}
