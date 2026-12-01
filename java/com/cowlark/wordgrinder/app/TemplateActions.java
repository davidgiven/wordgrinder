/* © 2020 David Given.
 * WordGrinder is licensed under the MIT open source licence. See COPYING.
 */
package com.cowlark.wordgrinder.app;

import com.cowlark.wordgrinder.BuildInfo;
import com.cowlark.wordgrinder.app.FileIO.FileAction;
import com.cowlark.wordgrinder.app.directories.DirectoriesGlobalSettings;
import com.cowlark.wordgrinder.document.DocumentSet;
import com.cowlark.wordgrinder.document.GlobalSettings;
import com.cowlark.wordgrinder.fileio.DocumentSetLoader;
import com.cowlark.wordgrinder.fileio.DocumentSetSaver;
import com.cowlark.wordgrinder.nativeinterface.System;
import com.cowlark.wordgrinder.nativeinterface.Screen;
import com.cowlark.wordgrinder.ui.Action;
import com.cowlark.wordgrinder.ui.FileBrowser;
import com.cowlark.wordgrinder.ui.Ui;
import com.cowlark.wordgrinder.utils.Injector.Inject;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static com.cowlark.wordgrinder.ui.Action.ActionResult.FAILED;
import static com.cowlark.wordgrinder.ui.Action.ActionResult.SUCCEEDED;

/** Commands for saving and creating document sets from templates. */
public final class TemplateActions
{
    /* Share the directory lookup between the template commands. */
    private abstract static class TemplateAction extends FileAction
    {
        private final GlobalSettings settings;
        private final System system;

        protected TemplateAction(WordProcessor wordProcessor, Ui ui, Screen screen, GlobalSettings settings, System system)
        {
            super(wordProcessor, ui, screen);
            this.settings = settings;
            this.system = system;
        }

        protected Path templateDirectory()
        {
            String templates = settings.directories.templates;
            return Path.of(templates != null ? templates
                    : DirectoriesGlobalSettings.defaultTemplates(system.getConfigDirectory()));
        }
    }

    /* Create a new document set from the default template, or use a vanilla blank set. */
    public static final class LoadDefaultTemplateAction extends TemplateAction
    {
        @Inject
        public LoadDefaultTemplateAction(WordProcessor wordProcessor, Ui ui, Screen screen, GlobalSettings settings, System system)
        {
            super(wordProcessor, ui, screen, settings, system);
        }

        @Override
        public ActionResult execute()
        {
            if (!confirmDiscard())
                return FAILED;

            /* Accept only the current format for the default template, as in Lua. */
            var ds = new DocumentSet();
            String warning = null;
            try
            {
                Path filename = templateDirectory().resolve("default.wg");
                if (!Files.notExists(filename))
                {
                    var loaded = DocumentSetLoader.load(filename.toString());
                    if (loaded.fileFormat == BuildInfo.FILE_FORMAT)
                        ds = loaded;
                    else
                        warning = "Cannot load default template: please update it.";
                }
            }
            catch (IOException | IllegalArgumentException e)
            {
                warning = "Cannot load default template.";
            }

            /* Install the new set without a filename, even when it came from a template. */
            ds.name = null;
            wordProcessor.changeDocumentSet(ds);
            if (warning != null)
                wordProcessor.nonmodalMessage(warning);
            return SUCCEEDED;
        }
    }

    /* Create a new document set from a selected template. */
    public static final class CreateDocumentSetFromTemplateAction extends TemplateAction
    {
        private final FileBrowser browser;

        @Inject
        public CreateDocumentSetFromTemplateAction(WordProcessor wordProcessor, Ui ui, Screen screen,
                GlobalSettings settings, System system, FileBrowser browser)
        {
            super(wordProcessor, ui, screen, settings, system);
            this.browser = browser;
        }

        @Override
        public ActionResult execute()
        {
            if (!confirmDiscard())
                return FAILED;

            /* Browse from the template directory without changing the normal browser location. */
            String filename;
            try
            {
                filename = browser.runFromDirectory(templateDirectory().toFile(), "Create Document Set from template",
                        "Select template:", false, "", () -> Action
                .of(RedrawScreenAction.class)
                .execute());
            }
            catch (IllegalArgumentException e)
            {
                wordProcessor.modalMessage("Directory inaccessible", e.getMessage());
                wordProcessor.queueRedraw();
                return FAILED;
            }
            if (filename == null)
            {
                wordProcessor.queueRedraw();
                return FAILED;
            }
            return loadDocumentSet(filename, true);
        }
    }

    /* Save a new template while keeping the active document set's name and flags. */
    public static final class SaveCurrentDocumentAsTemplateAction extends TemplateAction
    {
        private final FileBrowser browser;

        @Inject
        public SaveCurrentDocumentAsTemplateAction(WordProcessor wordProcessor, Ui ui, Screen screen,
                GlobalSettings settings, System system, FileBrowser browser)
        {
            super(wordProcessor, ui, screen, settings, system);
            this.browser = browser;
        }

        @Override
        public ActionResult execute()
        {
            /* Create the template directory on first use so it can be browsed. */
            String filename;
            try
            {
                Path directory = Files.createDirectories(templateDirectory());
                filename = browser.runFromDirectory(directory.toFile(), "Save Document Set as template",
                        "New template:", true, ".wg", () -> Action
                .of(RedrawScreenAction.class)
                .execute());
            }
            catch (IOException | IllegalArgumentException e)
            {
                wordProcessor.modalMessage("Directory inaccessible", e.getMessage());
                wordProcessor.queueRedraw();
                return FAILED;
            }
            if (filename == null)
            {
                wordProcessor.queueRedraw();
                return FAILED;
            }

            /* Save a copy with no stored filename. */
            ui.immediateMessage("Saving...");
            try
            {
                DocumentSetSaver.saveTemplate(filename, getDocumentSet());
            }
            catch (IOException e)
            {
                wordProcessor.modalMessage("Save failed", "The document could not be saved: " + e.getMessage());
                wordProcessor.queueRedraw();
                return FAILED;
            }
            wordProcessor.nonmodalMessage("Save succeeded.");
            return SUCCEEDED;
        }
    }
}
