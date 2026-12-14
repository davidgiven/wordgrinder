/* © 2008 David Given.
 * WordGrinder is licensed under the MIT open source licence. See the COPYING
 * file in this distribution for the full text.
 */
package com.cowlark.wordgrinder.fileio;

import com.cowlark.wordgrinder.document.Document;
import com.cowlark.wordgrinder.document.DocumentSet;
import com.cowlark.wordgrinder.document.Paragraph;
import com.cowlark.wordgrinder.document.Position;
import com.google.common.base.Preconditions;
import org.jspecify.annotations.Nullable;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.Writer;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * Writes the headerless metadata and paragraph sections of the streamt format.
 */
final class StreamtEncoder
{
    static void write(DocumentSet ds, Writer writer, boolean includeAddOns) throws IOException
    {
        write(ds, writer, includeAddOns, true);
    }

    static void write(DocumentSet ds, Writer writer, boolean includeAddOns, boolean includeName) throws IOException
    {
        /* Save the selection as a one-based index rather than duplicating its metadata. */
        int current = 0;
        for (int index = 0;
                index < ds
                        .getDocuments()
                        .size();
                index++)
        {
            if (ds.getCurrentDocument() != null && ds
                    .getDocuments()
                    .get(index) == ds.getCurrentDocument())
            {
                current = index + 1;
                break;
            }
        }
        if (current == 0)
            throw new IOException("Current document is missing from the document set.");

        /* Save metadata in alphabetical order, so we get repeatable files. */
        PrintWriter metadata = new PrintWriter(writer);
        new MetadataDumper(includeAddOns, includeName).dump(ds, metadata);
        if (metadata.checkError())
            throw new IOException("Could not write document-set metadata.");
        writer.write(".current: " + current + "\n");

        /* Write the numbered document sections with raw styled words. */
        for (int index = 0;
                index < ds
                        .getDocuments()
                        .size();
                index++)
        {
            writer.write("#" + (index + 1) + "\n");
            writeParagraphs(ds
                    .getDocuments()
                    .get(index), writer);
            writer.write(".\n");
        }
    }

    /* Preserve empty words and inline style markers in each paragraph line. */
    private static void writeParagraphs(Document document, Writer writer) throws IOException
    {
        for (Paragraph paragraph : document.getParagraphs())
        {
            String style = paragraph.getStyle();
            if (style.isEmpty() || style.equals("."))
                throw new IOException("Invalid paragraph style in streamt: " + style);
            writeToken(writer, style);
            for (String word : paragraph.getWords())
            {
                writer.write(' ');
                writeToken(writer, word);
            }
            writer.write('\n');
        }
    }

    /* Whitespace delimiters cannot be stored inside a streamt token. */
    private static void writeToken(Writer writer, String token) throws IOException
    {
        if (token.indexOf(' ') >= 0 || token.indexOf('\r') >= 0 || token.indexOf('\n') >= 0)
            throw new IOException("A paragraph style or word contains a streamt delimiter.");
        writer.write(token);
    }

    /* Lua counts bytes including style controls. Dumper adds the one-based offset. */
    private static int utf8Offset(Document document, int paragraph, int word, int offset)
    {
        if (offset == -1)
            return -1;
        Preconditions.checkArgument(paragraph >= 0 && paragraph < document.getParagraphs().size(),
                "Invalid cursor or mark position.");
        List<String> words = document.getParagraphs().get(paragraph).getWords();
        Preconditions.checkArgument(word >= 0 && word < words.size() && offset >= 0,
                "Invalid cursor or mark position.");
        String text = words.get(word);
        Preconditions.checkArgument(offset <= text.length()
                        && (offset == text.length() || !Character.isLowSurrogate(text.charAt(offset))),
                "Invalid UTF-16 cursor or mark offset.");
        return text
                .substring(0, offset)
                .getBytes(StandardCharsets.UTF_8).length;
    }

    /* Keep the live document unchanged while translating its saved metadata. */
    private static final class MetadataDumper extends Dumper
    {
        private final boolean includeAddOns;

        private final boolean includeName;

        private MetadataDumper(boolean includeAddOns, boolean includeName)
        {
            this.includeAddOns = includeAddOns;
            this.includeName = includeName;
        }

        @Override
        protected @Nullable Object fieldValue(Object owner, Field field) throws IllegalAccessException
        {
            /* Clipboard fragments carry only document content and their set wrapper. */
            if (owner instanceof DocumentSet)
            {
                String name = field.getName();
                if (name.equals("currentDocument") || (!includeAddOns && name.equals("settings"))
                        || (!includeName && name.equals("filename")))
                    return null;
            }
            if (owner instanceof Document document)
            {
                return switch (field.getName())
                {
                    case "paragraphs" -> null;
                    case "cursorOffset" ->
                    {
                        Position cursor = document.getCursor();
                        yield utf8Offset(document, cursor.paragraph(), cursor.word(), cursor.offset());
                    }
                    case "markOffset" ->
                    {
                        Position mark = document.getMark();
                        yield mark == null ? -1 : utf8Offset(document, mark.paragraph(), mark.word(), mark.offset());
                    }
                    default -> super.fieldValue(owner, field);
                };
            }
            return super.fieldValue(owner, field);
        }
    }
}
