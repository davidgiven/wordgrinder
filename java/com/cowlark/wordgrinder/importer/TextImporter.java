package com.cowlark.wordgrinder.importer;

import com.cowlark.wordgrinder.document.Document;
import com.cowlark.wordgrinder.document.Paragraph;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;

/**
 * Reads one plain-text paragraph per line, as in import/text.lua.
 */
public final class TextImporter implements Importer
{
    /* Match Lua's control-character class after the input has been decoded. */
    private static final Pattern CONTROLS = Pattern.compile("[\\x00-\\x1f\\x7f]");

    @Override
    public Document importDocument(InputStream input) throws IOException
    {
        /* Keep the initial blank paragraph if there is no input. */
        Document document = Document.createDetached("Imported document");
        BufferedReader lines = new BufferedReader(new InputStreamReader(input, StandardCharsets.UTF_8));
        String line = lines.readLine();
        if (line != null)
            document.paragraphs.clear();

        /* Discard controls before splitting each line into normal paragraph words. */
        while (line != null)
        {
            document.paragraphs.add(Paragraph
                    .builder()
                    .setDocumentStyle("P")
                    .setText(CONTROLS
                            .matcher(line)
                            .replaceAll(""))
                    .build());
            line = lines.readLine();
        }
        document.recountWords();
        return document;
    }
}
