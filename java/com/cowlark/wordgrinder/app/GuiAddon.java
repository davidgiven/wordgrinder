/* © 2021 David Given.
 * WordGrinder is licensed under the MIT open source licence. See licenses/COPYING.WordGrinder.
 */
package com.cowlark.wordgrinder.app;

import com.cowlark.wordgrinder.eventbus.EventBus;
import com.cowlark.wordgrinder.nativeinterface.Screen;
import com.cowlark.wordgrinder.nativeinterface.System;
import com.cowlark.wordgrinder.settings.GlobalSettings;
import com.cowlark.wordgrinder.settings.GuiGlobalSettings;
import com.cowlark.wordgrinder.ui.FailedActionException;
import com.cowlark.wordgrinder.ui.Form;
import com.cowlark.wordgrinder.ui.LabelWidget;
import com.cowlark.wordgrinder.ui.TextFieldWidget;
import com.cowlark.wordgrinder.ui.Ui;
import com.cowlark.wordgrinder.ui.VoidAction;
import com.cowlark.wordgrinder.ui.Widget;
import com.cowlark.wordgrinder.utils.Injector.Inject;
import java.io.IOException;

/**
 * Configuration user interface from gui.lua.
 */
public final class GuiAddon
{
    private final GlobalSettings settings;
    private final Ui ui;
    private final Screen screen;
    private final EventBus eventBus;
    private final System system;

    @Inject
    public GuiAddon(GlobalSettings settings, Ui ui, Screen screen, EventBus eventBus,
            System system)
    {
        this.settings = settings;
        this.ui = ui;
        this.screen = screen;
        this.eventBus = eventBus;
        this.system = system;
    }

    /* Use the same rows and columns for the labels and editable values. */
    private static LabelWidget label(int row, String text)
    {
        return new LabelWidget()
                .setBounds(1, row, 23, row)
                .setAlign(LabelWidget.Alignment.LEFT)
                .setValue(text);
    }

    private static TextFieldWidget field(int row, int right)
    {
        return new TextFieldWidget().setBounds(24, row, right, row);
    }

    /* Window dimensions and font sizes are integer pixel counts. */
    private static int parseNumber(String text)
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

    private void configure(ResizeScreenAction resize) throws FailedActionException
    {
        /* Copy the saved settings into fields so cancellation leaves the display alone. */
        GuiGlobalSettings gui = settings.gui;
        TextFieldWidget width = field(1, 34);
        TextFieldWidget height = field(3, 34);
        TextFieldWidget size = field(5, 34);
        TextFieldWidget regular = field(7, -2);
        TextFieldWidget italic = field(9, -2);
        TextFieldWidget bold = field(11, -2);
        TextFieldWidget boldItalic = field(13, -2);
        width.setValue(Integer.toString(gui.window_width));
        height.setValue(Integer.toString(gui.window_height));
        size.setValue(Integer.toString(gui.font_size));
        regular.setValue(gui.font_regular);
        italic.setValue(gui.font_italic);
        bold.setValue(gui.font_bold);
        boldItalic.setValue(gui.font_bolditalic);

        /* Ctrl+R resets the form without committing the defaults. */
        Runnable redraw = () -> AbstractEditorAction.redrawNow(eventBus);
        Form form = ui
                .newForm()
                .setTitle("Configure GUI")
                .setHeight(16)
                .setStretchy(false)
                .setRedraw(redraw)
                .setHelpText("RETURN to confirm, ESCAPE to cancel")
                .on("KEY_RETURN", Widget.Action.CONFIRM)
                .on("KEY_ENTER", Widget.Action.CONFIRM)
                .on("KEY_^R", (dialogue, key) -> {
                    GuiGlobalSettings defaults = new GuiGlobalSettings();
                    width.setValue(Integer.toString(defaults.window_width));
                    height.setValue(Integer.toString(defaults.window_height));
                    size.setValue(Integer.toString(defaults.font_size));
                    regular.setValue(defaults.font_regular);
                    italic.setValue(defaults.font_italic);
                    bold.setValue(defaults.font_bold);
                    boldItalic.setValue(defaults.font_bolditalic);
                    return Widget.Action.REDRAW;
                })
                .add(width)
                .add(height)
                .add(size)
                .add(regular)
                .add(italic)
                .add(bold)
                .add(boldItalic)
                .add(label(1, "Default window width:"))
                .add(label(3, "Default window height:"))
                .add(label(5, "Font size:"))
                .add(label(7, "Normal font:"))
                .add(label(9, "Italic font:"))
                .add(label(11, "Bold font:"))
                .add(label(13, "Bold/italic font:"))
                .add(new LabelWidget()
                        .setBounds(1, -1, -1, -1)
                        .setAlign(LabelWidget.Alignment.CENTRE)
                        .setValue("<^R to reset to default>"));

        /* Keep the dialogue open after an invalid parameter, as in Lua. */
        while (form.run())
        {
            int windowWidth = parseNumber(width.value);
            int windowHeight = parseNumber(height.value);
            int fontSize = parseNumber(size.value);
            if (windowWidth < 50)
                ui.showModalMessage("Invalid parameter", "Invalid window width", redraw);
            else if (windowHeight < 50)
                ui.showModalMessage("Invalid parameter", "Invalid window height", redraw);
            else if (fontSize < 1)
                ui.showModalMessage("Invalid parameter", "Invalid font size", redraw);
            else
            {
                /* Make the new global settings visible to the native display on startup. */
                gui.window_width = windowWidth;
                gui.window_height = windowHeight;
                gui.font_size = fontSize;
                gui.font_regular = regular.value;
                gui.font_italic = italic.value;
                gui.font_bold = bold.value;
                gui.font_bolditalic = boldItalic.value;

                /* Restart the display and synchronise before reading the new viewport. */
                screen.deinitScreen();
                screen.initScreen();
                screen.sync();
                resize.execute();
                AbstractEditorAction.queueAsyncRedraw(eventBus);

                /* Save the new configuration for subsequent sessions. */
                try
                {
                    settings.saveGlobalSettings(system.getConfigDirectory());
                }
                catch (IOException | IllegalArgumentException e)
                {
                    throw new FailedActionException("Settings could not be saved: " + e.getMessage());
                }
                return;
            }
        }

        AbstractEditorAction.queueAsyncRedraw(eventBus);
        throw new FailedActionException();
    }

    /* Open the add-on's configuration dialogue. */
    public static final class ConfigureGuiAction implements VoidAction
    {
        private final GuiAddon addon;
        private final ResizeScreenAction resize;

        @Inject
        public ConfigureGuiAction(GuiAddon addon, ResizeScreenAction resize)
        {
            this.addon = addon;
            this.resize = resize;
        }

        @Override
        public void execute() throws FailedActionException
        {
            addon.configure(resize);
        }
    }
}
