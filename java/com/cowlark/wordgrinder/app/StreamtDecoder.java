/* © 2008 David Given.
 * WordGrinder is licensed under the MIT open source licence. See the COPYING
 * file in this distribution for the full text.
 */
package com.cowlark.wordgrinder.app;

import com.cowlark.wordgrinder.document.Document;
import com.cowlark.wordgrinder.document.DocumentSet;
import com.cowlark.wordgrinder.document.DocumentStyle;
import com.cowlark.wordgrinder.fileio.Undumper;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.StringReader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/** Reads the dotted metadata and paragraph sections of the streamt format. */
final class StreamtDecoder
{
    static DocumentSet read(BufferedReader reader, Map<String, DocumentStyle> styles) throws IOException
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
        DocumentSetLoader.validateVersion(set.fileFormat);
        if (selected < 1 || selected > sections.size())
            throw new IOException("Invalid current document index.");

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
            DocumentSetLoader.finishDocument(document);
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
            document.paragraphs.add(DocumentSetLoader.paragraph(
                    styles, fields[0], List.of(fields).subList(1, fields.length)));
        }
    }
}
