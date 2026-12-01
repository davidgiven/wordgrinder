package com.cowlark.wordgrinder.importer;

import com.cowlark.wordgrinder.document.Document;
import java.io.IOException;
import java.io.InputStream;

/**
 * Converts byte input into a document. The caller owns the stream.
 */
public interface Importer
{
    Document importDocument(InputStream input) throws IOException;
}
