package com.cowlark.wordgrinder.app.htmlexport;

import com.cowlark.wordgrinder.app.AbstractEditorAction;
import com.cowlark.wordgrinder.app.WordProcessor;
import com.cowlark.wordgrinder.document.DocumentSet;
import com.cowlark.wordgrinder.eventbus.EventBus;
import com.cowlark.wordgrinder.settings.HtmlExportDocumentSetSettings;
import com.cowlark.wordgrinder.ui.FailedActionException;
import com.cowlark.wordgrinder.ui.Form;
import com.cowlark.wordgrinder.ui.LabelWidget;
import com.cowlark.wordgrinder.ui.TextFieldWidget;
import com.cowlark.wordgrinder.ui.Ui;
import com.cowlark.wordgrinder.ui.VoidAction;
import com.cowlark.wordgrinder.ui.Widget;
import com.cowlark.wordgrinder.utils.Injector.Inject;

/* Configure the tags used for inline HTML formatting. */
public final class ConfigureHTMLExportAction extends AbstractEditorAction implements VoidAction
{
    private final Ui ui;

    /* Work with the active editor and its current document set. */

    @Inject
    public ConfigureHTMLExportAction(WordProcessor wordProcessor, EventBus eventBus, Ui ui)
    {
        super(wordProcessor, eventBus);
        this.ui = ui;
    }

    /* Pair each editable tag with its label. */
    private static TextFieldWidget addTagField(Form form, int row, String label, String value)
    {
        TextFieldWidget field = new TextFieldWidget()
                .setBounds(16, row, -1, row)
                .setValue(value);
        form
                .add(new LabelWidget()
                        .setBounds(1, row, 14, row)
                        .setAlign(LabelWidget.Alignment.LEFT)
                        .setValue(label))
                .add(field);
        return field;
    }

    @Override
    public void execute() throws FailedActionException
    {
        /* Copy the saved values into the dialogue so cancellation leaves them intact. */
        DocumentSet ds = wordProcessor.getDocumentSet();
        HtmlExportDocumentSetSettings settings = ds.addOns.htmlexport;
        Form form = ui
                .newForm()
                .setTitle("Configure HTML Export")
                .setHeight(13)
                .setStretchy(false)
                .setRedraw(this::redrawNow)
                .setHelpText("RETURN to confirm, ESCAPE to cancel")
                .on("KEY_RETURN", Widget.Action.CONFIRM)
                .on("KEY_ENTER", Widget.Action.CONFIRM);
        TextFieldWidget underlineOn = addTagField(form, 1, "Underline on:", settings.underlineOn);
        TextFieldWidget underlineOff = addTagField(form, 3, "Underline off:", settings.underlineOff);
        TextFieldWidget italicOn = addTagField(form, 5, "Italics on:", settings.italicOn);
        TextFieldWidget italicOff = addTagField(form, 7, "Italics off:", settings.italicOff);
        TextFieldWidget boldOn = addTagField(form, 9, "Bold on:", settings.boldOn);
        TextFieldWidget boldOff = addTagField(form, 11, "Bold off:", settings.boldOff);

        /* Commit the edited tags only after confirmation. */
        boolean confirmed = form.run();
        if (confirmed)
        {
            settings.underlineOn = underlineOn.value;
            settings.underlineOff = underlineOff.value;
            settings.italicOn = italicOn.value;
            settings.italicOff = italicOff.value;
            settings.boldOn = boldOn.value;
            settings.boldOff = boldOff.value;
            ds.touch();
        }
        queueAsyncRedraw();
        if (!confirmed)
            throw new FailedActionException();
    }
}
