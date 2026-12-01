package com.cowlark.wordgrinder.app.htmlexport;

import com.cowlark.wordgrinder.app.RedrawScreenAction;
import com.cowlark.wordgrinder.app.WordProcessor;
import com.cowlark.wordgrinder.ui.Action;
import com.cowlark.wordgrinder.ui.Form;
import com.cowlark.wordgrinder.ui.LabelWidget;
import com.cowlark.wordgrinder.ui.TextFieldWidget;
import com.cowlark.wordgrinder.ui.VoidAction;
import com.cowlark.wordgrinder.ui.Widget;
import com.cowlark.wordgrinder.utils.Injector.Inject;

import static com.cowlark.wordgrinder.ui.Action.ActionResult.FAILED;
import static com.cowlark.wordgrinder.ui.Action.ActionResult.SUCCEEDED;

/* Configure the tags used for inline HTML formatting. */
public final class ConfigureHTMLExportAction implements VoidAction
{
    /* Work with the active editor and its current document set. */
    private final WordProcessor wordProcessor;

    @Inject
    public ConfigureHTMLExportAction(WordProcessor wordProcessor)
    {
        this.wordProcessor = wordProcessor;
    }

    @Override
    public ActionResult execute()
    {
        /* Copy the saved values into the dialogue so cancellation leaves them intact. */
        var ds = wordProcessor.getDocumentSet();
        var settings = ds.addOns.htmlexport;
        var form = wordProcessor
                .ui()
                .newForm()
                .setTitle("Configure HTML Export")
                .setHeight(13)
                .setStretchy(false)
                .setRedraw(() -> Action
                        .of(RedrawScreenAction.class)
                        .execute())
                .setHelpText("RETURN to confirm, ESCAPE to cancel")
                .on("KEY_RETURN", Widget.Action.CONFIRM)
                .on("KEY_ENTER", Widget.Action.CONFIRM);
        var underlineOn = addTagField(form, 1, "Underline on:", settings.underlineOn);
        var underlineOff = addTagField(form, 3, "Underline off:", settings.underlineOff);
        var italicOn = addTagField(form, 5, "Italics on:", settings.italicOn);
        var italicOff = addTagField(form, 7, "Italics off:", settings.italicOff);
        var boldOn = addTagField(form, 9, "Bold on:", settings.boldOn);
        var boldOff = addTagField(form, 11, "Bold off:", settings.boldOff);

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
        wordProcessor.queueRedraw();
        return confirmed ? SUCCEEDED : FAILED;
    }

    /* Pair each editable tag with its label. */
    private static TextFieldWidget addTagField(Form form, int row, String label, String value)
    {
        var field = new TextFieldWidget()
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
}
