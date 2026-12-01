/* © 2008 David Given.
 * WordGrinder is licensed under the MIT open source licence. See COPYING.
 */
package com.cowlark.wordgrinder.app;

import com.cowlark.wordgrinder.app.ApplicationActions.ChangeDocumentAction;
import com.cowlark.wordgrinder.document.Document;
import com.cowlark.wordgrinder.document.DocumentStylesSupplier;
import com.cowlark.wordgrinder.exporter.Exporter;
import com.cowlark.wordgrinder.exporter.HtmlExporter;
import com.cowlark.wordgrinder.exporter.HtmlExporter.Tag;
import com.cowlark.wordgrinder.exporter.LatexExporter;
import com.cowlark.wordgrinder.exporter.MarkdownExporter;
import com.cowlark.wordgrinder.exporter.OpenDocumentExporter;
import com.cowlark.wordgrinder.exporter.OrgExporter;
import com.cowlark.wordgrinder.exporter.RtfExporter;
import com.cowlark.wordgrinder.exporter.TextExporter;
import com.cowlark.wordgrinder.exporter.TroffExporter;
import com.cowlark.wordgrinder.fileio.AtomicFileWriter;
import com.cowlark.wordgrinder.importer.HtmlImporter;
import com.cowlark.wordgrinder.importer.Importer;
import com.cowlark.wordgrinder.importer.MarkdownImporter;
import com.cowlark.wordgrinder.importer.OpenDocumentImporter;
import com.cowlark.wordgrinder.importer.TextImporter;
import com.cowlark.wordgrinder.ui.Action;
import com.cowlark.wordgrinder.ui.FileBrowser;
import com.cowlark.wordgrinder.ui.LabelWidget;
import com.cowlark.wordgrinder.ui.TextFieldWidget;
import com.cowlark.wordgrinder.ui.VoidAction;
import com.cowlark.wordgrinder.ui.Widget;
import com.cowlark.wordgrinder.utils.Injector;
import com.cowlark.wordgrinder.utils.Injector.Inject;

import java.io.FileInputStream;
import java.io.IOException;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.function.Supplier;

import org.jspecify.annotations.Nullable;

import static com.cowlark.wordgrinder.ui.Action.ActionResult.FAILED;
import static com.cowlark.wordgrinder.ui.Action.ActionResult.SUCCEEDED;

/**
 * Import and export commands for the current document set.
 */
public final class ImportExportActions
{
    /* Associate the file dialogue titles and extensions with their converters. */
    public enum Format
    {
        ODT("ODT", ".odt", OpenDocumentImporter::new, OpenDocumentExporter.class),
        HTML("HTML", ".html", HtmlImporter::new, HtmlExporter.class),
        MARKDOWN("Markdown", ".md", MarkdownImporter::new, MarkdownExporter.class),
        TEXT("Text", ".txt", TextImporter::new, TextExporter.class),
        LATEX("LaTeX", ".tex", null, LatexExporter.class),
        TROFF("Troff", ".tr", null, TroffExporter.class),
        ORG("Org", ".org", null, OrgExporter.class),
        RTF("RTF", ".rtf", null, RtfExporter.class);

        private final String label;
        private final String extension;
        private final @Nullable Supplier<? extends Importer> importer;
        private final Class<? extends Exporter> exporter;

        Format(String label, String extension, @Nullable Supplier<? extends Importer> importer,
                Class<? extends Exporter> exporter)
        {
            this.label = label;
            this.extension = extension;
            this.importer = importer;
            this.exporter = exporter;
        }
    }

    /* Import a document from a supplied filename or the file browser. */
    public static class ImportFileAction extends EditorAction
    {
        private final FileBrowser browser;

        @Inject
        public ImportFileAction(WordProcessor wordProcessor, FileBrowser browser)
        {
            super(wordProcessor);
            this.browser = browser;
        }

        public ActionResult execute(Format format)
        {
            return execute(format, null);
        }

        public ActionResult execute(Format format, @Nullable String filename)
        {
            if (format.importer == null)
                return FAILED;
            if (filename == null)
            {
                filename = browser.run("Import " + format.label + " File", "Import from:", false,
                        null,
                        () -> Action
                                .of(RedrawScreenAction.class)
                                .execute());
                if (filename == null)
                    return FAILED;
            }

            /* Finish reading the file before adding anything to the active set. */
            wordProcessor
                    .ui()
                    .immediateMessage("Importing...");
            Document document;
            String leaf;
            try
            {
                leaf = Path
                        .of(filename)
                        .getFileName()
                        .toString();
                try (var input = new FileInputStream(filename))
                {
                    document = format.importer
                            .get()
                            .importDocument(input);
                }
            }
            catch (IOException | IllegalArgumentException e)
            {
                wordProcessor.modalMessage("Import failed", "The document could not be imported: " + e.getMessage());
                wordProcessor.queueRedraw();
                return FAILED;
            }

            /* Use the leaf name, appending a numeric suffix if it is already taken. */
            var set = getDocumentSet();
            String name = leaf;
            int suffix = 1;
            while (set.documentIndex.containsKey(name))
                name = leaf + "-" + suffix++;
            document.name = name;
            set.documents.add(document);
            set.documentIndex.put(name, document);
            set.touch();
            return Action
                    .of(ChangeDocumentAction.class)
                    .execute(name);
        }
    }

    /* Export only the current document, with a filename derived from its name. */
    public static class ExportFileAction extends EditorAction
    {
        private final FileBrowser browser;
        private final DocumentStylesSupplier styles;

        @Inject
        public ExportFileAction(WordProcessor wordProcessor, FileBrowser browser, DocumentStylesSupplier styles)
        {
            super(wordProcessor);
            this.browser = browser;
            this.styles = styles;
        }

        public ActionResult execute(Format format)
        {
            return execute(format, null);
        }

        public ActionResult execute(Format format, @Nullable String filename)
        {
            Document document = getCurrentDocument();
            if (filename == null)
            {
                filename = browser.runForSave("Export " + format.label + " File", "Export as:",
                        suggestedName(document, format.extension), format.extension,
                        () -> Action
                                .of(RedrawScreenAction.class)
                                .execute());
                if (filename == null)
                    return FAILED;
            }

            /* Write to a temporary file before replacing the chosen destination. */
            wordProcessor
                    .ui()
                    .immediateMessage("Exporting " + filename + "...");
            try
            {
                Path path = Path.of(filename);
                if (format == Format.ODT)
                {
                    var exporter = Injector.create(OpenDocumentExporter.class);
                    AtomicFileWriter.writeBytes(path, output -> exporter.exportDocument(document, output));
                }
                else
                {
                    Exporter exporter = exporter(format);
                    AtomicFileWriter.write(path, writer -> exporter.exportDocument(document, writer));
                }
            }
            catch (IOException | IllegalArgumentException e)
            {
                wordProcessor.modalMessage("Export failed", "The document could not be exported: " + e.getMessage());
                wordProcessor.queueRedraw();
                return FAILED;
            }
            wordProcessor.queueRedraw();
            return SUCCEEDED;
        }

        /* Read the active set's HTML tag preferences at export time. */
        private Exporter exporter(Format format)
        {
            if (format == Format.HTML)
            {
                return new HtmlExporter(styles, htmlSettings(getDocumentSet().addOns));
            }
            if (format == Format.TEXT)
                return new TextExporter();
            return Injector.create(format.exporter);
        }

        /* Suggest the current document's leaf name with the selected format's extension. */
        private static String suggestedName(Document document, String extension)
        {
            if (document.name == null || document.name.isEmpty())
                return "(unnamed)" + extension;
            String leaf = document.name.substring(Math.max(document.name.lastIndexOf('/'),
                    document.name.lastIndexOf('\\')) + 1);
            int dot = leaf.lastIndexOf('.');
            return (dot > 0 ? leaf.substring(0, dot) : leaf) + extension;
        }
    }

    /* Configure the tags used for inline HTML formatting. */
    public static class ConfigureHTMLExportAction extends EditorAction implements VoidAction
    {
        @Inject
        public ConfigureHTMLExportAction(WordProcessor wordProcessor)
        {
            super(wordProcessor);
        }

        @Override
        public ActionResult execute()
        {
            /* Copy the saved values into the dialogue so cancellation leaves them intact. */
            var set = getDocumentSet();
            var saved = htmlSettings(set.addOns);
            var form = wordProcessor.ui().newForm()
                    .setTitle("Configure HTML Export")
                    .setHeight(13)
                    .setStretchy(false)
                    .setRedraw(() -> Action.of(RedrawScreenAction.class).execute())
                    .setHelpText("RETURN to confirm, ESCAPE to cancel")
                    .on("KEY_RETURN", Widget.Action.CONFIRM)
                    .on("KEY_ENTER", Widget.Action.CONFIRM);
            var fields = new LinkedHashMap<Tag, TextFieldWidget>();
            int row = 1;
            for (Tag tag : Tag.values())
            {
                String label = switch (tag)
                {
                    case UNDERLINE_ON -> "Underline on:";
                    case UNDERLINE_OFF -> "Underline off:";
                    case ITALIC_ON -> "Italics on:";
                    case ITALIC_OFF -> "Italics off:";
                    case BOLD_ON -> "Bold on:";
                    case BOLD_OFF -> "Bold off:";
                };
                var field = new TextFieldWidget()
                        .setBounds(16, row, -1, row)
                        .setValue(tag.value(saved));
                form.add(new LabelWidget()
                        .setBounds(1, row, 14, row)
                        .setAlign(LabelWidget.Alignment.LEFT)
                        .setValue(label))
                        .add(field);
                fields.put(tag, field);
                row += 2;
            }

            /* Preserve any unrecognised keys alongside the six confirmed tag values. */
            boolean confirmed = form.run();
            if (confirmed)
            {
                var settings = new LinkedHashMap<Object, Object>(saved);
                fields.forEach((tag, field) -> settings.put(tag.key(), field.value));
                set.addOns.put("htmlexport", settings);
                set.touch();
            }
            wordProcessor.queueRedraw();
            return confirmed ? SUCCEEDED : FAILED;
        }
    }

    /* Use the per-set map exported by Lua and read by HtmlExporter. */
    private static Map<?, ?> htmlSettings(Map<String, Object> addOns)
    {
        Object settings = addOns.get("htmlexport");
        return settings instanceof Map<?, ?> tags ? tags : Map.of();
    }
}
