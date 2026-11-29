/* © 2008 David Given.
 * WordGrinder is licensed under the MIT open source licence. See the COPYING
 * file in this distribution for the full text.
 */
package com.cowlark.wordgrinder.app;

import com.cowlark.wordgrinder.BuildInfo;
import com.cowlark.wordgrinder.document.Document;
import com.cowlark.wordgrinder.document.DocumentSet;
import com.cowlark.wordgrinder.document.DocumentStyle;
import com.cowlark.wordgrinder.document.Paragraph;
import com.cowlark.wordgrinder.fileio.TMagic;
import java.io.BufferedInputStream;
import java.io.BufferedReader;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

/** Dispatches document-set files to the decoder for their header. */
final class DocumentSetLoader
{
    private static final String MAGIC = "WordGrinder dumpfile v1: this is not a text file!";
    private static final String ZMAGIC = "WordGrinder dumpfile v2: this is not a text file!";

    static DocumentSet load(String filename, Map<String, DocumentStyle> styles) throws IOException
    {
        /* Read only the ASCII header so compressed payload bytes reach the decoder intact. */
        try (var input = new BufferedInputStream(new FileInputStream(filename)))
        {
            String header = readHeader(input);
            DocumentSet set;
            if (ZMAGIC.equals(header))
                set = StreamzDecoder.read(input, styles);
            else if (TMagic.TMAGIC.equals(header))
                set = StreamtDecoder.read(new BufferedReader(new InputStreamReader(input, StandardCharsets.UTF_8)),
                        styles);
            else if (MAGIC.equals(header))
                set = StreamDecoder.read(new BufferedReader(new InputStreamReader(input, StandardCharsets.UTF_8)),
                        styles);
            else
                throw new IOException("'" + filename + "' is not a valid WordGrinder file.");

            set.name = filename;
            return set;
        }
        catch (IllegalArgumentException e)
        {
            throw new IOException("Invalid WordGrinder document set: " + e.getMessage(), e);
        }
    }

    /* Accept LF and CRLF headers and bound the work for an unrecognised file. */
    private static String readHeader(InputStream input) throws IOException
    {
        var header = new StringBuilder();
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

    /* Resolve saved styles through the current registry and keep empty paragraphs editable. */
    static Paragraph paragraph(Map<String, DocumentStyle> styles, String name, List<String> words)
            throws IOException
    {
        DocumentStyle style = styles.get(name);
        if (style == null)
            throw new IOException("Unknown paragraph style: " + name);
        return Paragraph.builder().setDocumentStyle(style)
                .setWords(words.isEmpty() ? List.of("") : words).build();
    }

    /* Restore the editor's coordinates and rebuild paragraph numbering. */
    static void finishDocument(Document document) throws IOException
    {
        /* Lua indexes UTF-8 bytes, while the editor indexes UTF-16 code units. */
        document.cursorOffset = utf16Offset(document, document.cursorParagraph, document.cursorWord,
                document.cursorOffset);
        if (document.markParagraph >= 0)
            document.markOffset = utf16Offset(document, document.markParagraph, document.markWord, document.markOffset);
        document.renumber();
    }

    /**
     * Converts a saved cursor or mark offset within a word from UTF-8 bytes to
     * UTF-16 code units for use as a Java string index.
     *
     * @param document the document containing the word
     * @param paragraph the zero-based paragraph index
     * @param word the zero-based word index within the paragraph
     * @param offset the zero-based UTF-8 byte offset within the word
     * @return the corresponding zero-based UTF-16 offset
     * @throws IOException if an index is out of bounds or the byte offset falls
     *     inside a UTF-8 sequence
     */
    private static int utf16Offset(Document document, int paragraph, int word, int offset) throws IOException
    {
        if (paragraph < 0 || paragraph >= document.paragraphs.size()
                || word < 0 || word >= document.paragraphs.get(paragraph).words().size() || offset < 0)
            throw new IOException("Invalid cursor or mark position.");

        String text = document.paragraphs.get(paragraph).words().get(word);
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
