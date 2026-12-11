package com.cowlark.wordgrinder.exporter;

import com.cowlark.wordgrinder.document.Document;
import com.cowlark.wordgrinder.document.Paragraph;
import java.io.IOException;
import java.io.Writer;

/**
 * Writes plain text as in export/text.lua.
 */
public final class TextExporter implements Exporter
{
    @Override
    public void exportDocument(Document document, Writer writer) throws IOException
    {
        /* Write the unstyled words, then end each paragraph with a newline. */
        for (Paragraph paragraph : document.getParagraphs())
        {
            writer.write(paragraph.toString());
            writer.write('\n');
        }
    }
}
