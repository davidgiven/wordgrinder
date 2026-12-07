/* © 2020 David Given.
 * WordGrinder is licensed under the MIT open source licence. See COPYING.
 */
package com.cowlark.wordgrinder.app;

import com.cowlark.wordgrinder.eventbus.EventBus;
import com.cowlark.wordgrinder.nativeinterface.System;
import com.cowlark.wordgrinder.settings.DirectoriesGlobalSettings;
import com.cowlark.wordgrinder.settings.GlobalSettings;
import com.cowlark.wordgrinder.ui.FailedActionException;
import com.cowlark.wordgrinder.ui.Form;
import com.cowlark.wordgrinder.ui.LabelWidget;
import com.cowlark.wordgrinder.ui.TextFieldWidget;
import com.cowlark.wordgrinder.ui.Ui;
import com.cowlark.wordgrinder.ui.VoidAction;
import com.cowlark.wordgrinder.ui.Widget;
import com.cowlark.wordgrinder.ui.WrappedLabelWidget;
import com.cowlark.wordgrinder.utils.Injector.Inject;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Configuration user interface from directories.lua.
 */
public final class DirectoriesAddon
{
    private final GlobalSettings settings;
    private final System system;
    private final Ui ui;
    private final EventBus eventBus;

    @Inject
    public DirectoriesAddon(GlobalSettings settings, System system, Ui ui, EventBus eventBus)
    {
        this.settings = settings;
        this.system = system;
        this.ui = ui;
        this.eventBus = eventBus;
    }

    /* Align the field labels with the Lua form. */
    private static LabelWidget label(int row, String text)
    {
        return new LabelWidget()
                .setBounds(1, row, 20, row)
                .setAlign(LabelWidget.Alignment.LEFT)
                .setValue(text);
    }

    private void configure() throws FailedActionException
    {
        /* Use the platform's template directory and show an unset autosave directory as blank. */
        String configDirectory = system.getConfigDirectory();
        DirectoriesGlobalSettings directories = settings.directories;
        TextFieldWidget templates = new TextFieldWidget()
                .setBounds(27, 1, -1, 1)
                .setValue(directories.templates == null
                        ? DirectoriesGlobalSettings.defaultTemplates(configDirectory) : directories.templates);
        TextFieldWidget autosaves = new TextFieldWidget()
                .setBounds(27, 3, -1, 3)
                .setValue(directories.autosaves == null ? "" : directories.autosaves);
        Form form = ui
                .newForm()
                .setTitle("Configure Templates")
                .setHeight(6)
                .setStretchy(false)
                .setRedraw(this::redraw)
                .setHelpText("RETURN to confirm, ESCAPE to cancel")
                .on("KEY_RETURN", Widget.Action.CONFIRM)
                .on("KEY_ENTER", Widget.Action.CONFIRM)
                .add(label(1, "Template directory:"))
                .add(templates)
                .add(label(3, "Autosave directory:"))
                .add(label(4, "(leave blank for default)"))
                .add(autosaves);

        /* Keep the dialogue open until both directories are usable or the user cancels. */
        while (form.run())
        {
            if (templates.value.isEmpty())
            {
                showError("Parameter error", "The templates directory cannot be empty.");
                continue;
            }
            String autosaveDirectory = autosaves.value.isEmpty() ? null : autosaves.value;
            if (!checkDirectory(templates.value) || (autosaveDirectory != null && !checkDirectory(autosaveDirectory)))
                continue;

            /* Apply validated settings and save them for the next run. */
            directories.templates = templates.value;
            directories.autosaves = autosaveDirectory;
            try
            {
                settings.saveGlobalSettings(configDirectory);
            }
            catch (IOException | IllegalArgumentException e)
            {
                showError("Settings could not be saved", e.getMessage());
                AbstractEditorAction.queueAsyncRedraw(eventBus);
                throw new FailedActionException();
            }
            AbstractEditorAction.queueAsyncRedraw(eventBus);
            return;
        }
        AbstractEditorAction.queueAsyncRedraw(eventBus);
        throw new FailedActionException();
    }

    /* Ask before creating missing directories, then check the resulting path. */
    private boolean checkDirectory(String directory)
    {
        try
        {
            Path path = Path.of(directory);
            if (Files.notExists(path))
            {
                if (!confirmCreation(directory))
                    return false;
                try
                {
                    Files.createDirectories(path);
                }
                catch (IOException e)
                {
                    showError("File system error", "Could not create '" + directory + "': " + e.getMessage());
                    return false;
                }
            }

            /* Distinguish ordinary files from directories that cannot be written to. */
            if (Files.isDirectory(path) && Files.isWritable(path))
                return true;
            String problem = Files.exists(path) && !Files.isDirectory(path)
                    ? " exists but is not a directory." : " is not a writable directory.";
            showError("File system error", "'" + directory + "'" + problem);
        }
        catch (IllegalArgumentException | SecurityException e)
        {
            showError("File system error", "'" + directory + "' is not accessible: " + e.getMessage());
        }
        return false;
    }

    /* Follow the Lua yes/no dialogue for missing directories. */
    private boolean confirmCreation(String directory)
    {
        return ui
                .newForm()
                .setTitle("Directory does not exist")
                .setHeight(2)
                .setStretchy(true)
                .setRedraw(this::redraw)
                .setHelpText("Y for yes, N for no, or ESCAPE to cancel")
                .on("y", Widget.Action.CONFIRM)
                .on("Y", Widget.Action.CONFIRM)
                .on("n", Widget.Action.CANCEL)
                .on("N", Widget.Action.CANCEL)
                .add(new WrappedLabelWidget()
                        .setBounds(1, 1, -1, -3)
                        .setValue("'" + directory + "' does not exist. Try to create it now?"))
                .run();
    }

    /* Draw the editor behind prompts and validation errors. */
    private void redraw()
    {
        AbstractEditorAction.redrawNow(eventBus);
    }

    private void showError(String title, String text)
    {
        ui.showModalMessage(title, text, this::redraw);
    }

    /* Open the add-on's configuration dialogue. */
    public static final class ConfigureDirectoriesAction implements VoidAction
    {
        private final DirectoriesAddon addon;

        @Inject
        public ConfigureDirectoriesAction(DirectoriesAddon addon)
        {
            this.addon = addon;
        }

        @Override
        public void execute() throws FailedActionException
        {
            addon.configure();
        }
    }
}
