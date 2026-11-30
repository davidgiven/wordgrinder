package com.cowlark.wordgrinder.fileio;

import com.cowlark.wordgrinder.document.Document;
import com.cowlark.wordgrinder.document.DocumentSet;
import com.cowlark.wordgrinder.document.DocumentStyle;
import com.cowlark.wordgrinder.document.Paragraph;
import com.cowlark.wordgrinder.nativeinterface.Clipboard;
import com.cowlark.wordgrinder.utils.Injector.Inject;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.StringReader;
import java.io.StringWriter;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/** Exchanges styled document fragments and plain text with the system clipboard. */
public final class DocumentClipboard
{
    private final Clipboard clipboard;

    @Inject
    public DocumentClipboard(Clipboard clipboard)
    {
        this.clipboard = clipboard;
    }

    /* Publish both formats together so other applications can read the plain text. */
    public void copy(Document document) throws IOException
    {
        clipboard.clipboardSet(exportText(document), encode(document));
    }

    /* Prefer WordGrinder data when the clipboard offers both formats. */
    public @Nullable Document read(Map<String, DocumentStyle> styles) throws IOException
    {
        var contents = clipboard.clipboardGet();
        if (contents.wordgrinderData() != null)
            return decode(contents.wordgrinderData(), styles);
        if (contents.text() != null)
            return importText(contents.text(), styles.get("P"));
        return null;
    }

    /* Save the copied document as the only document in a headerless streamt set. */
    private static byte[] encode(Document document) throws IOException
    {
        var set = new DocumentSet();
        set.current.name = "clipboard";
        set.current.paragraphs.clear();
        set.current.paragraphs.addAll(document.paragraphs);
        set.current.wordCount = document.wordCount;
        var output = new StringWriter();
        StreamtEncoder.write(set, output);
        return output.toString().getBytes(StandardCharsets.UTF_8);
    }

    /* Read the first document of the headerless clipboard set, matching Lua. */
    private static Document decode(byte[] data, Map<String, DocumentStyle> styles) throws IOException
    {
        var input = new BufferedReader(new StringReader(new String(data, StandardCharsets.UTF_8)));
        return StreamtDecoder.read(input, styles).documents.getFirst();
    }

    /* Strip style controls and separate words and paragraphs as in Lua's text exporter. */
    private static String exportText(Document document)
    {
        var text = new StringBuilder();
        for (var paragraph : document.paragraphs)
            text.append(paragraph).append('\n');
        return text.toString();
    }

    /* Make each line a plain paragraph and discard incoming control characters. */
    private static Document importText(String text, DocumentStyle style) throws IOException
    {
        var document = new Document();
        var input = new BufferedReader(new StringReader(text));
        String line = input.readLine();
        if (line != null)
            document.paragraphs.clear();
        while (line != null)
        {
            var words = List.of(line.replaceAll("[\\x00-\\x1f\\x7f]", "").trim().split(" +"));
            document.paragraphs.add(Paragraph.builder().setDocumentStyle(style).setWords(words).build());
            line = input.readLine();
        }
        return document;
    }
}
