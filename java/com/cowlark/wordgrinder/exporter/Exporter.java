package com.cowlark.wordgrinder.exporter;

import com.cowlark.wordgrinder.document.Document;
import java.io.IOException;
import java.io.Writer;

/**
 * Converts a document into character output. The caller owns the writer.
 */
public interface Exporter
{
    void exportDocument(Document document, Writer writer) throws IOException;
}
