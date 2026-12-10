package com.cowlark.wordgrinder.fileio;

import com.cowlark.wordgrinder.document.Document;
import com.cowlark.wordgrinder.document.DocumentSet;
import com.cowlark.wordgrinder.exporter.TextExporter;
import com.cowlark.wordgrinder.importer.TextImporter;
import com.cowlark.wordgrinder.nativeinterface.Clipboard;
import com.cowlark.wordgrinder.utils.Injector.Inject;
import org.jspecify.annotations.Nullable;
import java.io.BufferedReader;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.StringReader;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;

/**
 * Exchanges styled document fragments and plain text with the system clipboard.
 */
public final class DocumentClipboard
{
    private final Clipboard clipboard;

    @Inject
    public DocumentClipboard(Clipboard clipboard)
    {
        this.clipboard = clipboard;
    }

    /* Save the copied document as the only document in a headerless streamt set. */
    private static byte[] encode(Document document) throws IOException
    {
        DocumentSet ds = new DocumentSet();
        ds.renameDocument(ds.getCurrentDocument(), "clipboard");
        ds.getCurrentDocument().paragraphs.clear();
        ds.getCurrentDocument().paragraphs.addAll(document.paragraphs);
        ds.getCurrentDocument().wordCount = document.wordCount;
        StringWriter output = new StringWriter();
        StreamtEncoder.write(ds, output, false);
        return output
                .toString()
                .getBytes(StandardCharsets.UTF_8);
    }

    /* Read the first document of the headerless clipboard set, matching Lua. */
    private static Document decode(byte[] data) throws IOException
    {
        BufferedReader input = new BufferedReader(new StringReader(new String(data, StandardCharsets.UTF_8)));
        return StreamtDecoder
                .read(input)
                .getDocuments()
                .getFirst();
    }

    /* Publish both formats together so other applications can read the plain text. */
    public void copy(Document document) throws IOException
    {
        StringWriter text = new StringWriter();
        new TextExporter().exportDocument(document, text);
        clipboard.clipboardSet(text.toString(), encode(document));
    }

    /* Prefer WordGrinder data when the clipboard offers both formats. */
    public @Nullable Document read() throws IOException
    {
        Clipboard.Contents contents = clipboard.clipboardGet();
        if (contents.wordgrinderData() != null)
            return decode(contents.wordgrinderData());
        if (contents.text() != null)
            return new TextImporter().importDocument(new ByteArrayInputStream(contents
                    .text()
                    .getBytes(StandardCharsets.UTF_8)));
        return null;
    }
}
