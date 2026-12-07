/* © 2008 David Given.
 * WordGrinder is licensed under the MIT open source licence. See COPYING.
 */
package com.cowlark.wordgrinder.app;

import com.cowlark.wordgrinder.app.DocumentSetActions.ChangeDocumentAction;
import com.cowlark.wordgrinder.document.Document;
import com.cowlark.wordgrinder.document.DocumentSet;
import com.cowlark.wordgrinder.document.DocumentStylesSupplier;
import com.cowlark.wordgrinder.eventbus.EventBus;
import com.cowlark.wordgrinder.exporter.Exporter;
import com.cowlark.wordgrinder.exporter.HtmlExporter;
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
import com.cowlark.wordgrinder.ui.Command;
import com.cowlark.wordgrinder.ui.FailedActionException;
import com.cowlark.wordgrinder.ui.FileBrowser;
import com.cowlark.wordgrinder.ui.Ui;
import com.cowlark.wordgrinder.utils.Injector.Inject;
import org.jspecify.annotations.Nullable;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.function.Function;
import java.util.function.Supplier;

/**
 * Import and export commands for the current document set.
 */
public final class ImportExportActions
{
    /* Associate the file dialogue titles and extensions with their converters. */
    public enum Format
    {
        ODT("ODT", ".odt", OpenDocumentImporter::new, OpenDocumentExporter::new),
        HTML("HTML", ".html", HtmlImporter::new, HtmlExporter::new),
        MARKDOWN("Markdown", ".md", MarkdownImporter::new, MarkdownExporter::new),
        TEXT("Text", ".txt", TextImporter::new, styles -> new TextExporter()),
        LATEX("LaTeX", ".tex", null, LatexExporter::new),
        TROFF("Troff", ".tr", null, TroffExporter::new),
        ORG("Org", ".org", null, OrgExporter::new),
        RTF("RTF", ".rtf", null, RtfExporter::new);

        final String extension;
        final @Nullable Supplier<? extends Importer> importer;
        private final String label;
        private final Function<DocumentStylesSupplier, ? extends Exporter> exporter;

        Format(String label, String extension, @Nullable Supplier<? extends Importer> importer,
                Function<DocumentStylesSupplier, ? extends Exporter> exporter)
        {
            this.label = label;
            this.extension = extension;
            this.importer = importer;
            this.exporter = exporter;
        }

        /* Read a file without changing the active document set. */
        Document read(Path path) throws IOException
        {
            if (importer == null)
                throw new IllegalArgumentException("No importer for " + extension);
            try (InputStream input = Files.newInputStream(path))
            {
                return importer
                        .get()
                        .importDocument(input);
            }
        }

        /* Share atomic output and per-set HTML preferences between the menu and CLI. */
        void write(Path path, DocumentSet ds, Document document, DocumentStylesSupplier styles) throws IOException
        {
            if (this == ODT)
            {
                OpenDocumentExporter odt = new OpenDocumentExporter(styles);
                AtomicFileWriter.writeBytes(path, output -> odt.exportDocument(document, output));
            }
            else
            {
                Exporter writer = this == HTML
                        ? new HtmlExporter(styles, ds.addOns.htmlexport) : exporter.apply(styles);
                AtomicFileWriter.write(path, output -> writer.exportDocument(document, output));
            }
        }
    }

    /* Import a document from a supplied filename or the file browser. */
    public static class ImportFileAction extends AbstractEditorAction
    {
        private final Ui ui;

        private final FileBrowser browser;

        @Inject
        public ImportFileAction(WordProcessor wordProcessor, EventBus eventBus, Ui ui, FileBrowser browser)
        {
            super(wordProcessor, eventBus);
            this.ui = ui;
            this.browser = browser;
        }

        @Command
        public void execute(Format format) throws FailedActionException
        {
            execute(format, null);
        }

        @Command
        public void execute(Format format, @Nullable String filename) throws FailedActionException
        {
            if (format.importer == null)
                throw new FailedActionException();
            if (filename == null)
            {
                filename = browser.run("Import " + format.label + " File", "Import from:", false,
                        null,
                        this::redrawNow);
                if (filename == null)
                    throw new FailedActionException();
            }

            /* Finish reading the file before adding anything to the active set. */
            ui
                    .immediateMessage("Importing...");
            Document document;
            String leaf;
            try
            {
                leaf = Path
                        .of(filename)
                        .getFileName()
                        .toString();
                document = format.read(Path.of(filename));
            }
            catch (IOException | IllegalArgumentException e)
            {
                wordProcessor.modalMessage("Import failed", "The document could not be imported: " + e.getMessage());
                queueAsyncRedraw();
                throw new FailedActionException();
            }

            /* Use the leaf name, appending a numeric suffix if it is already taken. */
            DocumentSet ds = getDocumentSet();
            String name = leaf;
            int suffix = 1;
            while (ds
                    .findDocument(name)
                    .isPresent())
                name = leaf + "-" + suffix++;
            document.name = name;
            ds.documents.add(document);
            ds.documentIndex.put(name, document);
            ds.touch();
            Action
                    .of(ChangeDocumentAction.class)
                    .execute(name);
        }
    }

    /* Export only the current document, with a filename derived from its name. */
    public static class ExportFileAction extends AbstractEditorAction
    {
        private final Ui ui;

        private final FileBrowser browser;
        private final DocumentStylesSupplier styles;

        @Inject
        public ExportFileAction(WordProcessor wordProcessor, EventBus eventBus, Ui ui,
                FileBrowser browser, DocumentStylesSupplier styles)
        {
            super(wordProcessor, eventBus);
            this.ui = ui;
            this.browser = browser;
            this.styles = styles;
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

        @Command
        public void execute(Format format) throws FailedActionException
        {
            execute(format, null);
        }

        @Command
        public void execute(Format format, @Nullable String filename) throws FailedActionException
        {
            Document document = getCurrentDocument();
            if (filename == null)
            {
                filename = browser.runForSave("Export " + format.label + " File", "Export as:",
                        suggestedName(document, format.extension), format.extension,
                        this::redrawNow);
                if (filename == null)
                    throw new FailedActionException();
            }

            /* Write to a temporary file before replacing the chosen destination. */
            ui
                    .immediateMessage("Exporting " + filename + "...");
            try
            {
                format.write(Path.of(filename), getDocumentSet(), document, styles);
            }
            catch (IOException | IllegalArgumentException e)
            {
                wordProcessor.modalMessage("Export failed", "The document could not be exported: " + e.getMessage());
                queueAsyncRedraw();
                throw new FailedActionException();
            }
            queueAsyncRedraw();
        }
    }
}
