package com.cowlark.wordgrinder.importer;

import com.cowlark.wordgrinder.document.Document;
import java.io.IOException;
import java.io.Reader;

/** Converts character input into a document. The caller owns the reader. */
public interface Importer
{
    Document importDocument(Reader reader) throws IOException;
}
