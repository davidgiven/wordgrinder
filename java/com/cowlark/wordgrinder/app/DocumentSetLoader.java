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
import com.cowlark.wordgrinder.fileio.Undumper;
import java.io.BufferedReader;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Reads the streamt document-set format from fileio.lua. */
final class DocumentSetLoader
{
    private static final String MAGIC = "WordGrinder dumpfile v1: this is not a text file!";
    private static final String ZMAGIC = "WordGrinder dumpfile v2: this is not a text file!";

    static DocumentSet load(String filename, Map<String, DocumentStyle> styles) throws IOException
    {
        /* Detect the two older encodings before attempting to read text metadata. */
        try (var reader = new BufferedReader(new InputStreamReader(new FileInputStream(filename),
                StandardCharsets.UTF_8)))
        {
            String header = reader.readLine();
            if (MAGIC.equals(header) || ZMAGIC.equals(header))
                throw new IOException("The legacy WordGrinder dump format is unsupported.");
            if (!TMagic.TMAGIC.equals(header))
                throw new IOException("'" + filename + "' is not a valid WordGrinder file.");

            DocumentSet set = readText(reader, styles);
            set.name = filename;
            return set;
        }
        catch (IllegalArgumentException e)
        {
            throw new IOException("Invalid WordGrinder document set: " + e.getMessage(), e);
        }
    }

    private static DocumentSet readText(BufferedReader reader, Map<String, DocumentStyle> styles) throws IOException
    {
        /* Separate dotted metadata from the numbered paragraph-text sections. */
        var metadata = new ArrayList<String>();
        var sections = new HashMap<Integer, List<String>>();
        int selected = 1;
        String line;
        while ((line = reader.readLine()) != null)
        {
            if (line.startsWith("#"))
            {
                String id = line.substring(1);
                var section = new ArrayList<String>();
                while ((line = reader.readLine()) != null && !line.equals("."))
                    section.add(line);
                if (!id.equals("clipboard"))
                {
                    int index = Integer.parseInt(id);
                    if (index <= 0 || sections.putIfAbsent(index, section) != null)
                        throw new IOException("Invalid or duplicate document section #" + id);
                }
            }
            else if (line.startsWith(".current: "))
                selected = Integer.parseInt(line.substring(".current: ".length()));
            else if (line.startsWith("."))
            {
                if (!line.startsWith(".clipboard.") && !line.startsWith(".clipboard:"))
                    metadata.add(line);
            }
            else if (!line.isEmpty())
                throw new IOException("Malformed document-set line: " + line);
        }

        /* Previously, metadata was written twice, once by number and once by name. */
        var properties = new StringBuilder();
        for (String property : metadata)
        {
            if (property.startsWith(".documents."))
            {
                int start = ".documents.".length();
                int end = property.indexOf('.', start);
                int colon = property.indexOf(": ");
                if (end < 0 || colon < 0 || end >= colon)
                    throw new IOException("Malformed document property: " + property);
                String key = property.substring(start, end);
                if (!key.matches("[0-9]+"))
                    continue;
                int index = Integer.parseInt(key);
                if (index > sections.size() || !sections.containsKey(index))
                    throw new IOException("Missing document section #" + key);
            }
            properties.append(property).append('\n');
        }

        /* Populate the model with metadata, then resolve the saved document index. */
        var set = new DocumentSet();
        set.documents.clear();
        set.fileFormat = 1;
        new Undumper().undump(set, new BufferedReader(new StringReader(properties.toString())));
        if (set.fileFormat > BuildInfo.FILE_FORMAT)
            throw new IOException("This document belongs to a newer version of WordGrinder and cannot be loaded.");
        if (set.fileFormat < 1 || selected < 1 || selected > sections.size())
            throw new IOException("Invalid document format version or current document index.");

        for (int index = 1; index <= sections.size(); index++)
        {
            List<String> section = sections.get(index);
            if (section == null)
                throw new IOException("Missing document section #" + index);
            while (set.documents.size() < index)
                set.documents.add(null);
            Document document = set.documents.get(index - 1);
            if (document == null)
            {
                document = new Document();
                set.documents.set(index - 1, document);
            }
            readParagraphs(document, section, styles);
        }
        set.current = set.documents.get(selected - 1);
        return set;
    }

    private static void readParagraphs(Document document, List<String> section,
            Map<String, DocumentStyle> styles) throws IOException
    {
        /* Preserve empty words and embedded style bytes in each line. */
        if (!section.isEmpty())
            document.paragraphs.clear();
        for (String line : section)
        {
            String[] fields = line.split(" ", -1);
            DocumentStyle style = styles.get(fields[0]);
            if (style == null)
                throw new IOException("Unknown paragraph style: " + fields[0]);
            var builder = Paragraph.builder().setDocumentStyle(style);
            builder.setWords(fields.length == 1 ? List.of("") : List.of(fields).subList(1, fields.length));
            document.paragraphs.add(builder.build());
        }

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
