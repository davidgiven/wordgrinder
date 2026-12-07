/* © 2013 David Given.
 * WordGrinder is licensed under the MIT open source licence. See COPYING.
 */
package com.cowlark.wordgrinder.app.lookandfeel;


import com.cowlark.wordgrinder.app.AbstractEditorAction;
import com.cowlark.wordgrinder.app.WordProcessor;
import com.cowlark.wordgrinder.eventbus.EventBus;
import com.cowlark.wordgrinder.eventbus.RegisterAddonsEvent;
import com.cowlark.wordgrinder.nativeinterface.System;
import com.cowlark.wordgrinder.settings.GlobalSettings;
import com.cowlark.wordgrinder.settings.LookAndFeelGlobalSettings;
import com.cowlark.wordgrinder.ui.CheckboxWidget;
import com.cowlark.wordgrinder.ui.FailedActionException;
import com.cowlark.wordgrinder.ui.Form;
import com.cowlark.wordgrinder.ui.LabelWidget;
import com.cowlark.wordgrinder.ui.Palette;
import com.cowlark.wordgrinder.ui.TextFieldWidget;
import com.cowlark.wordgrinder.ui.ToggleWidget;
import com.cowlark.wordgrinder.ui.Ui;
import com.cowlark.wordgrinder.ui.VoidAction;
import com.cowlark.wordgrinder.ui.Widget.Action;
import com.cowlark.wordgrinder.utils.Injector.Inject;
import java.io.IOException;
import java.util.List;

/**
 * Configuration dialogue and theme selection from look-and-feel.lua.
 */
public final class LookAndFeelAddon
{
    private static final List<String> SCROLL_MODES = List.of("Fixed", "Jump");
    private final Ui ui;
    private final EventBus eventBus;

    @Inject
    public LookAndFeelAddon(Ui ui, EventBus eventBus, GlobalSettings settings)
    {
        this.ui = ui;
        this.eventBus = eventBus;
        eventBus.addEventListener(RegisterAddonsEvent.class, event -> applyTheme(settings.lookandfeel));
    }

    /* Apply the saved theme when registering add-ons, with Light as the default. */
    public void applyTheme(LookAndFeelGlobalSettings settings)
    {
        ui.setTheme(themeName(settings));
    }

    /* Use the Lua default for saved themes that are no longer available. */
    private static String themeName(LookAndFeelGlobalSettings settings)
    {
        return Palette.getTheme(settings.palette) == null ? "Light" : settings.palette;
    }

    /* A width is an integer number of terminal cells. */
    private static int parseWidth(String text)
    {
        try
        {
            return Integer.parseInt(text.trim());
        }
        catch (NumberFormatException e)
        {
            return 0;
        }
    }

    /**
     * Opens the configuration dialogue and applies confirmed values to the settings.
     */
    public boolean configure(LookAndFeelGlobalSettings settings)
    {
        /* Copy the settings into widgets so cancellation leaves the preferences intact. */
        List<String> themes = List.copyOf(Palette.getThemes());
        CheckboxWidget enabled = new CheckboxWidget()
                .setBounds(1, 1, -1, 1)
                .setLabel("Enable widescreen mode")
                .setValue(settings.enabled);
        TextFieldWidget width = new TextFieldWidget()
                .setBounds(-11, 3, -1, 3)
                .setValue(Integer.toString(settings.maxwidth));
        CheckboxWidget terminators = new CheckboxWidget()
                .setBounds(1, 5, -1, 5)
                .setLabel("Show terminators above and below document")
                .setValue(settings.terminators);
        CheckboxWidget dense = new CheckboxWidget()
                .setBounds(1, 7, -1, 7)
                .setLabel("Use dense paragraph layout")
                .setValue(settings.denseparagraphs);
        CheckboxWidget spaces = new CheckboxWidget()
                .setBounds(1, 9, -1, 9)
                .setLabel("Show an extra space after full stops")
                .setValue(settings.fullstopspaces);
        ToggleWidget palette = new ToggleWidget()
                .setBounds(1, 11, -1, 11)
                .setLabel("Colour theme")
                .setValues(themes)
                .setValue(themes.indexOf(themeName(settings)));
        ToggleWidget scrollMode = new ToggleWidget()
                .setBounds(1, 13, -1, 13)
                .setLabel("Scroll mode")
                .setValues(SCROLL_MODES)
                .setValue(Math.max(0, SCROLL_MODES.indexOf(settings.scrollmode)));

        /* Match the Lua layout and let RETURN confirm or ESCAPE cancel. */
        Form dialogue = ui
                .newForm()
                .setTitle("Configure Look and Feel")
                .setHeight(15)
                .setRedraw(this::redraw)
                .setHelpText("SPACE to toggle, RETURN to confirm, ESCAPE to cancel")
                .on("KEY_RETURN", Action.CONFIRM)
                .on("KEY_ENTER", Action.CONFIRM)
                .add(enabled)
                .add(new LabelWidget()
                        .setBounds(1, 3, -12, 3)
                        .setAlign(LabelWidget.Alignment.LEFT)
                        .setValue("Maximum allowed width"))
                .add(width)
                .add(terminators)
                .add(dense)
                .add(spaces)
                .add(palette)
                .add(scrollMode);

        /* Reopen the dialogue on an invalid width, retaining the user's other edits. */
        while (dialogue.run())
        {
            int maximumWidth = parseWidth(width.value);
            if (maximumWidth < 20)
            {
                showError("Parameter error", "The maximum width must be a valid number that's at least 20.");
                continue;
            }

            /* Commit the validated settings together. */
            settings.enabled = enabled.value;
            settings.maxwidth = maximumWidth;
            settings.terminators = terminators.value;
            settings.denseparagraphs = dense.value;
            settings.fullstopspaces = spaces.value;
            settings.palette = themes.get(palette.value);
            settings.scrollmode = SCROLL_MODES.get(scrollMode.value);
            return true;
        }
        return false;
    }

    /* Repaint the editor synchronously behind the dialogue. */
    private void redraw()
    {
        AbstractEditorAction.redrawNow(eventBus);
    }

    /* Restore the backdrop after dismissing an error. */
    private void showError(String title, String text)
    {
        ui.showModalMessage(title, text, this::redraw);
        redraw();
    }

    /* Each checkbox occupies one row across the dialogue. */

    /* Configure the global appearance and notify the active editor. */
    public static final class ConfigureLookAndFeelAction implements VoidAction
    {
        private final LookAndFeelAddon addon;
        private final GlobalSettings settings;
        private final System system;
        private final WordProcessor wordProcessor;

        @Inject
        public ConfigureLookAndFeelAction(LookAndFeelAddon addon, GlobalSettings settings, System system,
                WordProcessor wordProcessor)
        {
            this.addon = addon;
            this.settings = settings;
            this.system = system;
            this.wordProcessor = wordProcessor;
        }

        @Override
        public void execute() throws FailedActionException
        {
            if (!addon.configure(settings.lookandfeel))
                throw new FailedActionException();

            /* Apply the theme before the editor recomputes its layout. */
            wordProcessor.applyLookAndFeel();

            /* Report persistence errors without losing the user's session preferences. */
            try
            {
                settings.saveGlobalSettings(system.getConfigDirectory());
            }
            catch (IOException | IllegalArgumentException e)
            {
                addon.showError("Settings could not be saved", e.getMessage());
                throw new FailedActionException();
            }
        }
    }
}
