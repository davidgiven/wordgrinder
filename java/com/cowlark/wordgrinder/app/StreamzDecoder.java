/* © 2008 David Given.
 * WordGrinder is licensed under the MIT open source licence. See the COPYING
 * file in this distribution for the full text.
 */
package com.cowlark.wordgrinder.app;

import com.cowlark.wordgrinder.document.Document;
import com.cowlark.wordgrinder.document.DocumentSet;
import com.cowlark.wordgrinder.document.DocumentStyle;
import java.io.BufferedInputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.zip.InflaterInputStream;
import org.jspecify.annotations.Nullable;

/** Reads the compressed object graph of the streamz format. */
final class StreamzDecoder
{
    /* Match the tags in fileio.lua. */
    private static final int STOP = 0;
    private static final int TABLE = 1;
    private static final int BOOLEAN_TRUE = 2;
    private static final int BOOLEAN_FALSE = 3;
    private static final int STRING = 4;
    private static final int NUMBER = 5;
    private static final int CACHE = 6;
    private static final int NEGATIVE_NUMBER = 7;
    private static final int BRIEF_WORD = 8;
    private static final int DOCUMENT_SET = 100;
    private static final int DOCUMENT = 101;
    private static final int PARAGRAPH = 102;
    private static final int WORD = 103;
    private static final int MENU = 104;

    /* Cache slots are one-based on disk, including slots for scalars and booleans. */
    private final InputStream input;
    private final ArrayList<Object> cache = new ArrayList<>();

    private StreamzDecoder(InputStream input)
    {
        this.input = input;
    }

    static DocumentSet read(InputStream input, Map<String, DocumentStyle> styles) throws IOException
    {
        /* Decode and check the compressed stream before translating its object graph. */
        try (var payload = new BufferedInputStream(new InflaterInputStream(input)))
        {
            Table root = table(new StreamzDecoder(payload).readValue(0), DOCUMENT_SET);
            if (payload.read() != -1)
                throw new IOException("Unexpected data after the legacy document set.");
            return toDocumentSet(root, styles);
        }
    }

    /* Decode one tagged value, bounding the recursion for damaged files. */
    private @Nullable Object readValue(int depth) throws IOException
    {
        if (depth >= 128)
            throw new IOException("Legacy document data is nested too deeply.");
        int tag = readUnsigned();
        return switch (tag)
        {
            case STOP -> null;
            case CACHE -> readReference();
            case TABLE, DOCUMENT_SET, DOCUMENT, PARAGRAPH, MENU, WORD -> readTable(tag, depth + 1);
            case BOOLEAN_TRUE -> remember(true);
            case BOOLEAN_FALSE -> remember(false);
            case NUMBER -> remember(readUnsigned());
            case NEGATIVE_NUMBER -> remember(-readUnsigned());
            case STRING -> remember(readString());
            /* Words used to be objects of their own; they've been replaced with simple strings. */
            case BRIEF_WORD -> remember(string(readValue(depth + 1)));
            default -> throw new IOException("Unknown legacy document tag " + tag + ".");
        };
    }

    /* Allocate a cache slot before populating a table, so references can point back to it. */
    private Object readTable(int tag, int depth) throws IOException
    {
        var table = new Table(tag, new LinkedHashMap<>());
        int slot = cache.size();
        remember(table);
        int count = readUnsigned();
        for (int index = 0; index < count; index++)
            table.entries.put(index + 1, readValue(depth));

        /* Read the keyed part until the nil terminator. */
        Object key;
        while ((key = readValue(depth)) != null)
        {
            if (!(key instanceof String || key instanceof Integer || key instanceof Boolean))
                throw new IOException("Invalid legacy document table key.");
            table.entries.put(key, readValue(depth));
        }

        /* Replace the old word object in its original cache slot. */
        if (tag == WORD)
        {
            String text = string(table.get("text"));
            cache.set(slot, text);
            return text;
        }
        return table;
    }

    private Object remember(Object value)
    {
        cache.add(value);
        return value;
    }

    private Object readReference() throws IOException
    {
        int index = readUnsigned();
        if (index <= 0 || index > cache.size())
            throw new IOException("Invalid legacy document cache reference " + index + ".");
        return cache.get(index - 1);
    }

    /* String lengths count bytes, including any embedded word style controls. */
    private String readString() throws IOException
    {
        int length = readUnsigned();
        byte[] bytes = input.readNBytes(length);
        if (bytes.length != length)
            throw new EOFException("Truncated legacy document string.");
        return new String(bytes, StandardCharsets.UTF_8);
    }

    /* Lua's readu8 represents integers with the original one- to six-byte UTF-8 encoding. */
    private int readUnsigned() throws IOException
    {
        int first = readByte();
        if (first < 0x80)
            return first;
        if (first < 0xc0 || first >= 0xfe)
            throw new IOException("Invalid legacy document integer.");

        /* Count the leading ones and accumulate six bits from each continuation byte. */
        int length = Integer.numberOfLeadingZeros(~(first << 24));
        int value = first & (0x7f >> length);
        for (int index = 1; index < length; index++)
        {
            int next = readByte();
            if ((next & 0xc0) != 0x80)
                throw new IOException("Invalid legacy document integer continuation.");
            value = (value << 6) | (next & 0x3f);
        }
        return value;
    }

    private int readByte() throws IOException
    {
        int value = input.read();
        if (value < 0)
            throw new EOFException("Truncated legacy document data.");
        return value;
    }

    private static DocumentSet toDocumentSet(Table root, Map<String, DocumentStyle> styles) throws IOException
    {
        /* Restore set preferences, including search text saved as a list in older files. */
        var set = new DocumentSet();
        set.fileFormat = integer(root, "fileformat", 1);
        DocumentSetLoader.validateVersion(set.fileFormat);
        set.statusBar = bool(root, "statusbar", true);
        set.findText = searchText(root.get("findtext"));
        set.replaceText = searchText(root.get("replacetext"));
        if (root.get("addons") != null)
            copyAddOns(table(root.get("addons"), TABLE), set.addOns, 0);
        if (root.get("menu") != null)
        {
            Table menu = table(root.get("menu"), MENU);
            if (menu.get("accelerators") != null)
            {
                Table bindings = table(menu.get("accelerators"), TABLE);
                for (var entry : bindings.entries.entrySet())
                    set.menu.accelerators.put(string(entry.getKey()), string(entry.getValue()));
            }
        }

        /* Restore the ordered documents, using the saved table identity to select the current one. */
        Table documents = table(root.get("documents"), TABLE);
        Table selected = table(root.get("current"), DOCUMENT);
        set.documents.clear();
        set.documentIndex.clear();
        for (int index = 1; documents.get(index) != null; index++)
        {
            Table saved = table(documents.get(index), DOCUMENT);
            Document document = toDocument(saved, styles);
            set.documents.add(document);
            if (document.name != null)
                set.documentIndex.put(document.name, document);
            if (saved == selected)
                set.current = document;
        }
        if (!set.documents.contains(set.current))
            throw new IOException("Invalid current document reference.");
        if (root.get("clipboard") != null)
            set.clipboard = toDocument(table(root.get("clipboard"), DOCUMENT), styles);
        return set;
    }

    private static Document toDocument(Table saved, Map<String, DocumentStyle> styles) throws IOException
    {
        /* Lua stores cursor and mark coordinates one-based, with absent marks left unset. */
        var document = new Document();
        if (saved.get("name") != null)
            document.name = string(saved.get("name"));
        document.viewMode = integer(saved, "viewmode", document.viewMode);
        document.margin = integer(saved, "margin", document.margin);
        document.stickySelection = bool(saved, "sticky_selection", false);
        document.cursorParagraph = integer(saved, "cp", 1) - 1;
        document.cursorWord = integer(saved, "cw", 1) - 1;
        document.cursorOffset = integer(saved, "co", 1) - 1;
        document.markParagraph = integer(saved, "mp", 0) - 1;
        document.markWord = integer(saved, "mw", 0) - 1;
        document.markOffset = integer(saved, "mo", 0) - 1;

        /* Old paragraphs refer to a style table; only its name is needed now. */
        if (saved.get(1) != null)
            document.paragraphs.clear();
        for (int index = 1; saved.get(index) != null; index++)
        {
            Table paragraph = table(saved.get(index), PARAGRAPH);
            Object style = paragraph.get("style");
            if (style instanceof Table styleTable)
                style = styleTable.get("name");
            var words = new ArrayList<String>();
            for (int word = 1; paragraph.get(word) != null; word++)
                words.add(string(paragraph.get(word)));
            document.paragraphs.add(DocumentSetLoader.paragraph(styles, string(style), words));
        }
        DocumentSetLoader.finishDocument(document);
        return document;
    }

    /* Translate add-on tables into the same string-keyed maps and scalar types as streamt. */
    private static void copyAddOns(Table source, Map<String, Object> target, int depth) throws IOException
    {
        if (depth >= 128)
            throw new IOException("Legacy add-on data is cyclic or nested too deeply.");
        for (var entry : source.entries.entrySet())
        {
            if (entry.getValue() instanceof Table child)
            {
                var values = new LinkedHashMap<String, Object>();
                copyAddOns(child, values, depth + 1);
                target.put(entry.getKey().toString(), values);
            }
            else if (entry.getValue() instanceof Integer value)
                target.put(entry.getKey().toString(), value.longValue());
            else if (entry.getValue() != null)
                target.put(entry.getKey().toString(), entry.getValue());
        }
    }

    private static @Nullable String searchText(@Nullable Object value) throws IOException
    {
        if (value instanceof Table table)
            value = table.get(1);
        return value == null ? null : string(value);
    }

    private static int integer(Table table, String key, int fallback) throws IOException
    {
        Object value = table.get(key);
        if (value == null)
            return fallback;
        if (value instanceof Integer number)
            return number;
        throw new IOException("Expected a legacy integer for " + key + ".");
    }

    private static boolean bool(Table table, String key, boolean fallback) throws IOException
    {
        Object value = table.get(key);
        if (value == null)
            return fallback;
        if (value instanceof Boolean flag)
            return flag;
        throw new IOException("Expected a legacy boolean for " + key + ".");
    }

    private static String string(@Nullable Object value) throws IOException
    {
        if (value instanceof String text)
            return text;
        throw new IOException("Expected a legacy string.");
    }

    private static Table table(@Nullable Object value, int tag) throws IOException
    {
        if (value instanceof Table table && table.tag == tag)
            return table;
        throw new IOException("Expected a legacy table with tag " + tag + ".");
    }

    /* Retain object identity independently of table contents, which can reference other tables. */
    private record Table(int tag, Map<Object, Object> entries)
    {
        @Nullable Object get(Object key)
        {
            return entries.get(key);
        }
    }
}
