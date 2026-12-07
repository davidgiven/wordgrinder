/* © 2013 David Given.
 * WordGrinder is licensed under the MIT open source licence. See COPYING.
 */
package com.cowlark.wordgrinder.app.statusbar_pagecount;

import com.cowlark.wordgrinder.app.AbstractEditorAction;
import com.cowlark.wordgrinder.app.WordProcessor;
import com.cowlark.wordgrinder.document.DocumentSet;
import com.cowlark.wordgrinder.eventbus.BuildStatusBarEvent;
import com.cowlark.wordgrinder.eventbus.EventBus;
import com.cowlark.wordgrinder.settings.StatusbarPageCountDocumentSetSettings;
import com.cowlark.wordgrinder.ui.CheckboxWidget;
import com.cowlark.wordgrinder.ui.FailedActionException;
import com.cowlark.wordgrinder.ui.Form;
import com.cowlark.wordgrinder.ui.LabelWidget;
import com.cowlark.wordgrinder.ui.TextFieldWidget;
import com.cowlark.wordgrinder.ui.Ui;
import com.cowlark.wordgrinder.ui.VoidAction;
import com.cowlark.wordgrinder.ui.Widget;
import com.cowlark.wordgrinder.utils.Injector.Inject;
import com.cowlark.wordgrinder.utils.Injector.Provider;

/**
 * Shows the approximate page count for the active document.
 */
public final class StatusbarPageCountAddon
{
    /* Build the status bar using the settings of the active document set. */
    @Inject
    public StatusbarPageCountAddon(EventBus eventBus, Provider<WordProcessor> editor)
    {
        eventBus.addEventListener(BuildStatusBarEvent.class, event -> {
            DocumentSet ds = editor.get().getDocumentSet();
            StatusbarPageCountDocumentSetSettings settings = ds.addOns.pagecount;
            if (settings.enabled && settings.wordsperpage > 0)
            {
                int pages = ds.current.wordCount / settings.wordsperpage;
                event.fields.add(new BuildStatusBarEvent.Field(80, pages + (pages == 1 ? " page" : " pages")));
            }
        });
    }

    /* Configuration user interface. */
    public static final class ConfigurePageCountAction extends AbstractEditorAction implements VoidAction
    {
        private final Ui ui;

        @Inject
        public ConfigurePageCountAction(WordProcessor wordProcessor, EventBus eventBus, Ui ui)
        {
            super(wordProcessor, eventBus);
            this.ui = ui;
        }

        @Override
        public void execute() throws FailedActionException
        {
            /* Copy the settings into the dialogue so cancellation leaves them intact. */
            DocumentSet ds = wordProcessor.getDocumentSet();
            StatusbarPageCountDocumentSetSettings settings = ds.addOns.pagecount;

            Runnable redraw = this::redrawNow;
            CheckboxWidget enabled = new CheckboxWidget()
                    .setBounds(1, 1, -1, 1)
                    .setLabel("Show approximate page count")
                    .setValue(settings.enabled);
            TextFieldWidget count = new TextFieldWidget()
                    .setBounds(-11, 3, -1, 3)
                    .setValue(Integer.toString(settings.wordsperpage));
            Form form = ui
                    .newForm()
                    .setTitle("Configure Page Count")
                    .setHeight(5)
                    .setStretchy(false)
                    .setRedraw(redraw)
                    .setHelpText("SPACE to toggle, RETURN to confirm, ESCAPE to cancel")
                    .on("KEY_RETURN", Widget.Action.CONFIRM)
                    .on("KEY_ENTER", Widget.Action.CONFIRM)
                    .add(enabled)
                    .add(new LabelWidget()
                            .setBounds(1, 3, 32, 3)
                            .setAlign(LabelWidget.Alignment.LEFT)
                            .setValue("Number of words per page:"))
                    .add(count);

            /* Keep the dialogue open until the page size is valid or the user cancels. */
            while (form.run())
            {
                int wordsPerPage;
                try
                {
                    wordsPerPage = Integer.parseInt(count.value.strip());
                }
                catch (NumberFormatException e)
                {
                    wordsPerPage = 0;
                }
                if (wordsPerPage <= 0)
                {
                    ui.showModalMessage("Parameter error",
                            "The number of words per page must be a positive whole number.", redraw);
                    continue;
                }

                /* Store the confirmed values and repaint the status bar. */
                settings.enabled = enabled.value;
                settings.wordsperpage = wordsPerPage;
                ds.touch();
                queueAsyncRedraw();
                return;
            }
            queueAsyncRedraw();
            throw new FailedActionException();
        }
    }
}
