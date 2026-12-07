/* © 2008 David Given.
 * WordGrinder is licensed under the MIT open source licence. See COPYING.
 */
package com.cowlark.wordgrinder.app.scrapbook;

import com.cowlark.wordgrinder.app.AbstractEditorAction;
import com.cowlark.wordgrinder.app.ClipboardActions.CopyAction;
import com.cowlark.wordgrinder.app.TypingActions.DeleteAction;
import com.cowlark.wordgrinder.app.WordProcessor;
import com.cowlark.wordgrinder.app.undo.UndoAddon;
import com.cowlark.wordgrinder.document.Document;
import com.cowlark.wordgrinder.document.DocumentSet;
import com.cowlark.wordgrinder.document.Paragraph;
import com.cowlark.wordgrinder.eventbus.EventBus;
import com.cowlark.wordgrinder.fileio.DocumentClipboard;
import com.cowlark.wordgrinder.settings.ScrapbookDocumentSetSettings;
import com.cowlark.wordgrinder.ui.Action;
import com.cowlark.wordgrinder.ui.CheckboxWidget;
import com.cowlark.wordgrinder.ui.FailedActionException;
import com.cowlark.wordgrinder.ui.Form;
import com.cowlark.wordgrinder.ui.LabelWidget;
import com.cowlark.wordgrinder.ui.TextFieldWidget;
import com.cowlark.wordgrinder.ui.Ui;
import com.cowlark.wordgrinder.ui.VoidAction;
import com.cowlark.wordgrinder.ui.Widget;
import com.cowlark.wordgrinder.utils.Injector.Inject;
import com.google.common.collect.ImmutableList;
import org.jspecify.annotations.Nullable;
import java.io.IOException;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * Collects styled fragments in a document within the current set.
 */
public final class ScrapbookAddon
{
    private final UndoAddon undo;

    @Inject
    public ScrapbookAddon(UndoAddon undo)
    {
        this.undo = undo;
    }

    /* Expand Lua's timestamp fields without interpreting percent signs in the document name. */
    private String makeTimestamp(String pattern, String name)
    {
        String time = LocalDateTime
                .now()
                .format(DateTimeFormatter.ofPattern("uuuu-MM-dd.HHmm", Locale.ROOT));
        StringBuilder result = new StringBuilder();
        for (int i = 0; i < pattern.length(); i++)
        {
            char c = pattern.charAt(i);
            if (c == '%' && i + 1 < pattern.length())
            {
                switch (pattern.charAt(i + 1))
                {
                    case 'n', 'N' -> result.append(name);
                    case 't', 'T' -> result.append(time);
                    case '%' -> result.append('%');
                    default ->
                    {
                        result.append(c);
                        continue;
                    }
                }
                i++;
            }
            else
                result.append(c);
        }
        return result.toString();
    }

    /* Read and verify the styled fragment before editing either document. */
    private abstract static class ScrapbookAction extends AbstractEditorAction implements VoidAction
    {
        private final DocumentClipboard clipboard;
        private final ScrapbookAddon addon;

        protected ScrapbookAction(WordProcessor wordProcessor, EventBus eventBus, DocumentClipboard clipboard, ScrapbookAddon addon)
        {
            super(wordProcessor, eventBus);
            this.clipboard = clipboard;
            this.addon = addon;
        }

        protected void append(boolean fromSelection, boolean cut) throws FailedActionException
        {
            DocumentSet ds = getDocumentSet();
            Document source = ds.current;
            ScrapbookDocumentSetSettings settings = ds.addOns.scrapbook;
            if (settings.document.isEmpty())
                throw new FailedActionException("The scrapbook document name cannot be empty.");

            /* Copy the selection without clearing it until the clipboard is readable. */
            if (fromSelection)
            {
                if (source.markParagraph < 0)
                    throw new FailedActionException("There's nothing selected.");
                Action
                        .of(CopyAction.class)
                        .execute(true);
            }
            Document fragment;
            try
            {
                fragment = clipboard.read();
            }
            catch (IOException | IllegalArgumentException e)
            {
                throw new FailedActionException("Could not read the clipboard: " + e.getMessage());
            }
            if (fragment == null)
                throw new FailedActionException("There's nothing on the clipboard.");

            /* Prepare the optional heading before mutating the selection. */
            Paragraph heading = null;
            if (settings.timestamp)
            {
                String timestamp = addon.makeTimestamp(settings.pattern, source.name == null ? "(unnamed)" : source.name);
                String[] words = timestamp
                        .strip()
                        .split("\\s+");
                heading = Paragraph
                        .builder()
                        .setDocumentStyle("H1")
                        .setWords(words)
                        .build();
            }

            /* Cut only after the fragment has been captured. */
            if (cut)
            {
                addon.undo.checkpoint(source);
                Action
                        .of(DeleteAction.class)
                        .execute();
            }
            else if (fromSelection)
                unsetMark(source);

            /* Open or create the scrapbook without switching away from the source document. */
            Document scrapbook = ds
                    .findDocument(settings.document)
                    .orElse(null);
            if (scrapbook == null)
            {
                scrapbook = new Document();
                scrapbook.name = settings.document;
                ds.documents.add(scrapbook);
                ds.documentIndex.put(scrapbook.name, scrapbook);
                wordProcessor.nonmodalMessage("Creating scrapbook in document '" + scrapbook.name + "'.");
            }
            if (!cut || scrapbook != source)
                addon.undo.checkpoint(scrapbook);

            /* Append an optional heading and paste the fragment into a plain paragraph. */
            if (heading != null)
                scrapbook.paragraphs.add(heading);
            scrapbook.paragraphs.add(fragment.paragraphs
                    .getFirst()
                    .withStyle("P"));
            scrapbook.paragraphs.addAll(fragment.paragraphs.subList(1, fragment.paragraphs.size()));
            scrapbook.cursorParagraph = scrapbook.paragraphs.size() - 1;
            ImmutableList<String> lastWords = scrapbook.paragraphs
                    .getLast()
                    .words();
            scrapbook.cursorWord = lastWords.size() - 1;
            scrapbook.cursorOffset = lastWords
                    .getLast()
                    .length();
            unsetMark(scrapbook);
            scrapbook.renumber(wordProcessor.getDocumentStyles());
            ds.touch();
            wordProcessor.nonmodalMessage("Fragment added to scrapbook.");
        }
    }

    public static final class CutToScrapbookAction extends ScrapbookAction
    {
        @Inject
        public CutToScrapbookAction(WordProcessor wordProcessor, EventBus eventBus, DocumentClipboard clipboard, ScrapbookAddon addon)
        {
            super(wordProcessor, eventBus, clipboard, addon);
        }

        @Override
        public void execute() throws FailedActionException
        {
            append(true, true);
        }
    }

    public static final class CopyToScrapbookAction extends ScrapbookAction
    {
        @Inject
        public CopyToScrapbookAction(WordProcessor wordProcessor, EventBus eventBus, DocumentClipboard clipboard, ScrapbookAddon addon)
        {
            super(wordProcessor, eventBus, clipboard, addon);
        }

        @Override
        public void execute() throws FailedActionException
        {
            append(true, false);
        }
    }

    public static final class PasteToScrapbookAction extends ScrapbookAction
    {
        @Inject
        public PasteToScrapbookAction(WordProcessor wordProcessor, EventBus eventBus, DocumentClipboard clipboard, ScrapbookAddon addon)
        {
            super(wordProcessor, eventBus, clipboard, addon);
        }

        @Override
        public void execute() throws FailedActionException
        {
            append(false, false);
        }
    }

    /* Configure the destination document and the optional timestamp heading. */
    public static final class ConfigureScrapbookAction extends AbstractEditorAction implements VoidAction
    {
        private final Ui ui;
        private final ScrapbookAddon addon;

        @Inject
        public ConfigureScrapbookAction(WordProcessor wordProcessor, EventBus eventBus, Ui ui, ScrapbookAddon addon)
        {
            super(wordProcessor, eventBus);
            this.ui = ui;
            this.addon = addon;
        }

        private static LabelWidget label(int row, String value)
        {
            return new LabelWidget()
                    .setBounds(1, row, 32, row)
                    .setAlign(LabelWidget.Alignment.LEFT)
                    .setValue(value);
        }

        private static @Nullable String validationError(String document, String pattern)
        {
            if (document.isEmpty())
                return "The document name cannot be empty.";
            if (pattern.isEmpty())
                return "The timestamp pattern cannot be empty.";
            for (int i = 0; i < pattern.length(); i++)
            {
                if (pattern.charAt(i) == '%' && (++i == pattern.length() || "%nNtT".indexOf(pattern.charAt(i)) < 0))
                    return "The timestamp pattern can only contain %%, %N or %T fields.";
            }
            return null;
        }

        @Override
        public void execute() throws FailedActionException
        {
            TextFieldWidget destination;
            CheckboxWidget timestamp;
            LabelWidget example;
            TextFieldWidget pattern;

            DocumentSet ds = getDocumentSet();
            ScrapbookDocumentSetSettings settings = ds.addOns.scrapbook;
            String name = ds.current.name == null ? "(unnamed)" : ds.current.name;

            /* Refresh the example whenever the pattern field is drawn. */
            class TimestampPatternField extends TextFieldWidget
            {
                private final LabelWidget preview;

                TimestampPatternField(LabelWidget preview)
                {
                    this.preview = preview;
                }

                @Override
                public void draw()
                {
                    super.draw();
                    preview.setValue("(Example timestamp: " + addon.makeTimestamp(value, name) + ")");
                    preview.draw();
                }
            }

            Form form = ui
                    .newForm()
                    .setTitle("Configure Timestamp")
                    .setHeight(9)
                    .setRedraw(this::redrawNow)
                    .setHelpText("SPACE to toggle, RETURN to confirm, ESCAPE to cancel")
                    .on("KEY_RETURN", Widget.Action.CONFIRM)
                    .on("KEY_ENTER", Widget.Action.CONFIRM)
                    .add(label(1, "Name of scrapbook document:"))
                    .add(destination = new TextFieldWidget()
                            .setBounds(33, 1, -1, 1)
                            .setValue(settings.document))
                    .add(timestamp = new CheckboxWidget()
                            .setBounds(1, 3, -1, 3)
                            .setLabel("Enable timestamp")
                            .setValue(settings.timestamp))
                    .add(label(5, "Timestamp pattern:"))
                    .add(example = new LabelWidget().setBounds(1, 7, -1, 7))
                    .add(pattern = new TimestampPatternField(example)
                            .setBounds(33, 5, -1, 5)
                            .setValue(settings.pattern));

            /* Validate edits before storing them in the document set. */
            while (form.run())
            {
                String error = validationError(destination.value, pattern.value);
                if (error != null)
                {
                    ui.showModalMessage("Parameter error", error, this::redrawNow);
                    continue;
                }
                settings.document = destination.value;
                settings.timestamp = timestamp.value;
                settings.pattern = pattern.value;
                ds.touch();
                queueAsyncRedraw();
                return;
            }
            queueAsyncRedraw();
            throw new FailedActionException();
        }
    }
}
