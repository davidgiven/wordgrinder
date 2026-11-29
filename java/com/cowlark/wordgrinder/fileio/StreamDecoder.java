/* © 2008 David Given.
 * WordGrinder is licensed under the MIT open source licence. See the COPYING
 * file in this distribution for the full text.
 */
package com.cowlark.wordgrinder.fileio;

import com.cowlark.wordgrinder.document.DocumentSet;
import com.cowlark.wordgrinder.document.DocumentStyle;
import java.io.BufferedReader;
import java.io.EOFException;
import java.io.IOException;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/** Reads the line-based tokens of the original document-set stream. */
final class StreamDecoder extends LegacyStreamDecoder
{
    /* Read tokens and string contents from the same line stream. */
    private final BufferedReader input;

    private StreamDecoder(BufferedReader input)
    {
        this.input = input;
    }

    static DocumentSet read(BufferedReader input, Map<String, DocumentStyle> styles) throws IOException
    {
        return new StreamDecoder(input).readDocumentSet(styles);
    }

    /* A decimal token references an existing cache slot; the other tokens are tags. */
    @Override
    @Nullable Object readToken(int depth) throws IOException
    {
        String token = readLine();
        return switch (token)
        {
            case "." -> null;
            case "T" -> readTable(TableKind.TABLE, depth + 1);
            case "DS" -> readTable(TableKind.DOCUMENT_SET, depth + 1);
            case "D" -> readTable(TableKind.DOCUMENT, depth + 1);
            case "P" -> readTable(TableKind.PARAGRAPH, depth + 1);
            case "W" -> readTable(TableKind.WORD, depth + 1);
            case "M" -> readTable(TableKind.MENU, depth + 1);
            case "S" -> remember(readLine());
            case "N" -> remember(readInteger(readLine()));
            case "B" -> remember(readLine().equals("T"));
            default -> readReference(readInteger(token));
        };
    }

    /* Unlike streamz, table counts occupy a complete decimal line. */
    @Override
    int readCount() throws IOException
    {
        int count = readInteger(readLine());
        if (count < 0)
            throw new IOException("Negative legacy document table count.");
        return count;
    }

    /* Accept trailing line breaks after the final table. */
    @Override
    boolean hasTrailingData() throws IOException
    {
        String line;
        while ((line = input.readLine()) != null)
        {
            if (!line.isEmpty())
                return true;
        }
        return false;
    }

    /* Integers use signed decimal notation in v1. */
    private static int readInteger(String line) throws IOException
    {
        try
        {
            return Integer.parseInt(line);
        }
        catch (NumberFormatException e)
        {
            throw new IOException("Invalid legacy document number or tag: " + line, e);
        }
    }

    /* An empty line is valid string content, while EOF is a truncated value. */
    private String readLine() throws IOException
    {
        String line = input.readLine();
        if (line == null)
            throw new EOFException("Truncated legacy document data.");
        return line;
    }
}
