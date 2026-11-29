/* © 2008 David Given.
 * WordGrinder is licensed under the MIT open source licence. See the COPYING
 * file in this distribution for the full text.
 */
package com.cowlark.wordgrinder.app;

import com.cowlark.wordgrinder.BuildInfo;
import com.cowlark.wordgrinder.document.DocumentSet;
import com.cowlark.wordgrinder.fileio.DocumentSetLoader;
import com.cowlark.wordgrinder.ui.Action;
import com.cowlark.wordgrinder.ui.FileBrowser;
import com.cowlark.wordgrinder.ui.MenuSettings;
import com.cowlark.wordgrinder.ui.VoidAction;
import com.cowlark.wordgrinder.ui.Widget;
import com.cowlark.wordgrinder.ui.WrappedLabelWidget;
import com.cowlark.wordgrinder.utils.Injector.Inject;
import java.io.IOException;
import org.jspecify.annotations.Nullable;

import static com.cowlark.wordgrinder.ui.Action.ActionResult.FAILED;
import static com.cowlark.wordgrinder.ui.Action.ActionResult.SUCCEEDED;

/** Actions that load and save WordGrinder files. */
public final class FileIO
{
    private FileIO()
    {
    }

    /* Load a document set from a supplied filename or from the file browser. */
    public static class LoadDocumentSetAction implements VoidAction
    {
        private final WordProcessor wordProcessor;
        private final FileBrowser browser;

        @Inject
        public LoadDocumentSetAction(WordProcessor wordProcessor, FileBrowser browser)
        {
            this.wordProcessor = wordProcessor;
            this.browser = browser;
        }

        @Override
        public ActionResult execute()
        {
            return execute(null);
        }

        public ActionResult execute(@Nullable String filename)
        {
            /* Ask before discarding unsaved edits, even when a filename was supplied. */
            if (wordProcessor.getDocumentSet().changed && !confirmDiscard())
            {
                wordProcessor.queueRedraw();
                return FAILED;
            }
            if (filename == null)
            {
                filename = browser.run("Load Document Set", "Load file:", false, null, this::redraw);
                if (filename == null)
                    return FAILED;
            }

            /* Report progress before blocking on I/O. */
            wordProcessor.ui().drawStatusLine("Loading " + filename + "...");
            wordProcessor.screen().sync();
            DocumentSet loaded;
            try
            {
                loaded = DocumentSetLoader.load(filename, wordProcessor.getDocumentStyles());
            }
            catch (IOException e)
            {
                wordProcessor.modalMessage("Load failed", e.getMessage());
                wordProcessor.queueRedraw();
                return FAILED;
            }

            /* Upgrade older documents and reset their menu bindings, as in Lua. */
            boolean upgraded = loaded.fileFormat < BuildInfo.FILE_FORMAT;
            if (upgraded)
            {
                if (loaded.fileFormat < 2)
                    loaded.statusBar = true;
                loaded.fileFormat = BuildInfo.FILE_FORMAT;
                loaded.menu = new MenuSettings();
            }
            wordProcessor.changeDocumentSet(loaded);
            if (upgraded)
                wordProcessor.modalMessage("Document upgraded",
                        "This document belongs to an earlier version of WordGrinder. Saving it may make it "
                                + "incompatible with that version. Its keybindings have been reset to their defaults.");
            return SUCCEEDED;
        }

        /* A negative answer or cancellation leaves the active document set in place. */
        private boolean confirmDiscard()
        {
            return wordProcessor.ui().newForm()
                    .setTitle("Document set not saved!")
                    .setHeight(2)
                    .setStretchy(true)
                    .setRedraw(this::redraw)
                    .setHelpText("Y for yes, N for no, or ESCAPE to cancel")
                    .on("y", Widget.Action.CONFIRM).on("Y", Widget.Action.CONFIRM)
                    .on("n", Widget.Action.CANCEL).on("N", Widget.Action.CANCEL)
                    .add(new WrappedLabelWidget().setBounds(1, 1, -1, -3).setValue(
                            "Some of the documents in this document set contain unsaved edits. "
                                    + "Are you sure you want to discard them, without saving first?"))
                    .run();
        }

        private void redraw()
        {
            Action.of(RedrawScreenAction.class).execute();
        }
    }
}
