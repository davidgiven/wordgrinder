/* © 2008 David Given.
 * WordGrinder is licensed under the MIT open source licence. See the COPYING
 * file in this distribution for the full text.
 */
package com.cowlark.wordgrinder.fileio;

import com.cowlark.wordgrinder.BuildInfo;
import com.cowlark.wordgrinder.document.Document;
import com.cowlark.wordgrinder.document.DocumentSet;
import com.cowlark.wordgrinder.document.Paragraph;
import com.cowlark.wordgrinder.document.Position;
import java.io.BufferedInputStream;
import java.io.BufferedReader;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * Dispatches document-set files to the decoder for their header.
 */
public final class DocumentSetLoader
{
    private static final String MAGIC = "WordGrinder dumpfile v1: this is not a text file!";
    private static final String ZMAGIC = "WordGrinder dumpfile v2: this is not a text file!";

    public static DocumentSet load(String filename) throws IOException
    {
        /* Read only the ASCII header so compressed payload bytes reach the decoder intact. */
        try (BufferedInputStream input = new BufferedInputStream(new FileInputStream(filename)))
        {
            String header = readHeader(input);
            DocumentSet ds;
            if (ZMAGIC.equals(header))
                ds = StreamzDecoder.read(input);
            else if (TMagic.TMAGIC.equals(header))
                ds = StreamtDecoder.read(new BufferedReader(new InputStreamReader(input, StandardCharsets.UTF_8)));
            else if (MAGIC.equals(header))
                ds = StreamDecoder.read(new BufferedReader(new InputStreamReader(input, StandardCharsets.UTF_8)));
            else
                throw new IOException("'" + filename + "' is not a valid WordGrinder file.");

            ds.setFilename(filename);
            return ds;
        }
        catch (IllegalArgumentException e)
        {
            throw new IOException("Invalid WordGrinder document set: " + e.getMessage(), e);
        }
    }

    /* Accept LF and CRLF headers and bound the work for an unrecognised file. */
    private static String readHeader(InputStream input) throws IOException
    {
        StringBuilder header = new StringBuilder();
        int value;
        while (header.length() <= TMagic.TMAGIC.length()
                && (value = input.read()) != -1 && value != '\n')
        {
            if (value == '\r')
            {
                input.mark(1);
                if (input.read() != '\n')
                    input.reset();
                break;
            }
            header.append((char) value);
        }
        return header.toString();
    }

    /* Check the version before constructing the decoded documents. */
    static void validateVersion(int version) throws IOException
    {
        if (version > BuildInfo.FILE_FORMAT)
            throw new IOException("This document belongs to a newer version of WordGrinder and cannot be loaded.");
        if (version < 1)
            throw new IOException("Invalid document format version.");
    }

    /* Retain the saved style name and keep empty paragraphs editable. */
    static Paragraph paragraph(String name, List<String> words)
    {
        return Paragraph
                .builder()
                .setDocumentStyle(name)
                .setWords(words.isEmpty() ? List.of("") : words)
                .build();
    }

    /* Restore the editor's coordinates and recount its words. */
    static void finishDocument(Document document) throws IOException
    {
        /* Lua indexes UTF-8 bytes, while the editor indexes UTF-16 code units. */
        Position cursor = document.getCursor();
        document.setCursor(cursor.withOffset(utf16Offset(document, cursor.paragraph(), cursor.word(), cursor.offset())));
        Position mark = document.getMark();
        if (mark != null)
            document.setMark(mark.withOffset(utf16Offset(document, mark.paragraph(), mark.word(), mark.offset())));
        document.recountWords();
    }

    /**
     * Converts a saved cursor or mark offset within a word from UTF-8 bytes to
     * UTF-16 code units for use as a Java string index.
     *
     * @param document  the document containing the word
     * @param paragraph the zero-based paragraph index
     * @param word      the zero-based word index within the paragraph
     * @param offset    the zero-based UTF-8 byte offset within the word
     * @return the corresponding zero-based UTF-16 offset
     * @throws IOException if an index is out of bounds or the byte offset falls
     *                     inside a UTF-8 sequence
     */
    private static int utf16Offset(Document document, int paragraph, int word, int offset) throws IOException
    {
        if (paragraph < 0 || paragraph >= document.getParagraphs().size()
                || word < 0 || word >= document.getParagraphs()
                .get(paragraph)
                .getWords()
                .size() || offset < 0)
            throw new IOException("Invalid cursor or mark position.");

        String text = document.getParagraphs()
                .get(paragraph)
                .getWords()
                .get(word);
        int index = 0;
        while (offset > 0 && index < text.length())
        {
            int character = text.codePointAt(index);
            offset -= character < 0x80 ? 1 : character < 0x800 ? 2 : character < 0x10000 ? 3 : 4;
            index += Character.charCount(character);
        }
        if (offset != 0)
            throw new IOException("Invalid UTF-8 cursor or mark offset.");
        return index;
    }
}
