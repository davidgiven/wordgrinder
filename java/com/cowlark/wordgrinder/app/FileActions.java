/* © 2008 David Given.
 * WordGrinder is licensed under the MIT open source licence. See the COPYING
 * file in this distribution for the full text.
 */
package com.cowlark.wordgrinder.app;

import com.cowlark.wordgrinder.BuildInfo;
import com.cowlark.wordgrinder.document.DocumentSet;
import com.cowlark.wordgrinder.eventbus.EventBus;
import com.cowlark.wordgrinder.fileio.DocumentSetLoader;
import com.cowlark.wordgrinder.fileio.DocumentSetSaver;
import com.cowlark.wordgrinder.nativeinterface.Screen;
import com.cowlark.wordgrinder.ui.FailedActionException;
import com.cowlark.wordgrinder.ui.FileBrowser;
import com.cowlark.wordgrinder.ui.MenuSettings;
import com.cowlark.wordgrinder.ui.Ui;
import com.cowlark.wordgrinder.ui.VoidAction;
import com.cowlark.wordgrinder.ui.Widget;
import com.cowlark.wordgrinder.ui.WrappedLabelWidget;
import com.cowlark.wordgrinder.utils.Injector.Inject;
import org.jspecify.annotations.Nullable;
import java.io.IOException;

/**
 * Actions that load and save WordGrinder files.
 */
public final class FileActions
{
    private FileActions()
    {
    }

    /* Upgrade older documents and reset their menu bindings, as in Lua. */
    static boolean upgradeDocumentSet(DocumentSet ds)
    {
        if (ds.fileFormat >= BuildInfo.FILE_FORMAT)
            return false;
        if (ds.fileFormat < 2)
            ds.statusBar = true;
        ds.fileFormat = BuildInfo.FILE_FORMAT;
        ds.menu = new MenuSettings();
        return true;
    }

    /* Share the editor and its file dialogue helpers with file and template commands. */
    abstract static class FileAction extends AbstractEditorAction implements VoidAction
    {
        /* Keep the display services available to file and template commands. */
        protected final Ui ui;
        protected final Screen screen;

        protected FileAction(WordProcessor wordProcessor, EventBus eventBus, Ui ui, Screen screen)
        {
            super(wordProcessor, eventBus);
            this.ui = ui;
            this.screen = screen;
        }

        /* Load and upgrade a document set before installing it in the editor. */
        protected final void loadDocumentSet(String filename, boolean fromTemplate) throws FailedActionException
        {
            /* Report progress before blocking on I/O. */
            ui.drawStatusLine("Loading " + filename + "...");
            screen.sync();
            DocumentSet loaded;
            try
            {
                loaded = DocumentSetLoader.load(filename);
            }
            catch (IOException e)
            {
                wordProcessor.modalMessage("Load failed", e.getMessage());
                queueAsyncRedraw();
                throw new FailedActionException();
            }

            boolean upgraded = upgradeDocumentSet(loaded);
            if (fromTemplate)
                loaded.name = null;
            wordProcessor.changeDocumentSet(loaded);
            if (upgraded)
                wordProcessor.modalMessage("Document upgraded",
                        "This document belongs to an earlier version of WordGrinder. Saving it may make it "
                                + "incompatible with that version. Its keybindings have been reset to their defaults.");
        }

        /* A negative answer or cancellation leaves the active document set in place. */
        protected final boolean confirmDiscard()
        {
            if (!getDocumentSet().changed)
                return true;

            boolean confirmed = ui
                    .newForm()
                    .setTitle("Document set not saved!")
                    .setHeight(2)
                    .setStretchy(true)
                    .setRedraw(this::redrawNow)
                    .setHelpText("Y for yes, N for no, or ESCAPE to cancel")
                    .on("y", Widget.Action.CONFIRM)
                    .on("Y", Widget.Action.CONFIRM)
                    .on("n", Widget.Action.CANCEL)
                    .on("N", Widget.Action.CANCEL)
                    .add(new WrappedLabelWidget()
                            .setBounds(1, 1, -1, -3)
                            .setValue(
                                    "Some of the documents in this document set contain unsaved edits. "
                                            + "Are you sure you want to discard them, without saving first?"))
                    .run();
            if (!confirmed)
                queueAsyncRedraw();
            return confirmed;
        }
    }

    /* Load a document set from a supplied filename or from the file browser. */
    public static class LoadDocumentSetAction extends FileAction
    {
        private final FileBrowser browser;

        @Inject
        public LoadDocumentSetAction(WordProcessor wordProcessor, EventBus eventBus, Ui ui,
                Screen screen, FileBrowser browser)
        {
            super(wordProcessor, eventBus, ui, screen);
            this.browser = browser;
        }

        @Override
        public void execute() throws FailedActionException
        {
            execute(null);
        }

        public void execute(@Nullable String filename) throws FailedActionException
        {
            /* Ask before discarding unsaved edits, even when a filename was supplied. */
            if (!confirmDiscard())
                throw new FailedActionException();
            if (filename == null)
            {
                filename = browser.run("Load Document Set", "Load file:", false, null, this::redrawNow);
                if (filename == null)
                    throw new FailedActionException();
            }

            loadDocumentSet(filename, false);
        }
    }

    /* Save under the current name, asking for one if the set is unnamed. */
    public static class SaveCurrentDocumentAction extends FileAction
    {
        private final SaveCurrentDocumentAsAction saveAs;

        @Inject
        public SaveCurrentDocumentAction(WordProcessor wordProcessor, EventBus eventBus, Ui ui,
                Screen screen, SaveCurrentDocumentAsAction saveAs)
        {
            super(wordProcessor, eventBus, ui, screen);
            this.saveAs = saveAs;
        }

        @Override
        public void execute() throws FailedActionException
        {
            saveAs.execute(getDocumentSet().name);
        }
    }

    /* Save a set under a supplied filename or a destination chosen in the browser. */
    public static class SaveCurrentDocumentAsAction extends FileAction
    {
        private final FileBrowser browser;

        @Inject
        public SaveCurrentDocumentAsAction(WordProcessor wordProcessor, EventBus eventBus, Ui ui,
                Screen screen, FileBrowser browser)
        {
            super(wordProcessor, eventBus, ui, screen);
            this.browser = browser;
        }

        @Override
        public void execute() throws FailedActionException
        {
            execute(null);
        }

        public void execute(@Nullable String filename) throws FailedActionException
        {
            /* Add .wg to browser selections without an extension. */
            if (filename == null)
            {
                filename = browser.runForSave("Save Document Set", "Save as:", ".wg", this::redrawNow);
                if (filename == null)
                    throw new FailedActionException();
            }

            /* Report progress before blocking on I/O. */
            ui.drawStatusLine("Saving...");
            screen.sync();
            DocumentSet ds = getDocumentSet();
            try
            {
                DocumentSetSaver.save(filename, ds);
            }
            catch (IOException e)
            {
                wordProcessor.modalMessage("Save failed", "The document could not be saved: " + e.getMessage());
                queueAsyncRedraw();
                throw new FailedActionException();
            }

            /* Commit the new name and clean state once the file has been replaced. */
            ds.name = filename;
            ds.changed = false;
            ds.justChanged = false;
            wordProcessor.nonmodalMessage("Save succeeded.");
        }
    }
}
