/* © 2008 David Given.
 * WordGrinder is licensed under the MIT open source licence. See the COPYING
 * file in this distribution for the full text.
 */
package com.cowlark.wordgrinder.fileio;

import com.cowlark.wordgrinder.document.Document;
import com.cowlark.wordgrinder.document.DocumentSet;
import com.cowlark.wordgrinder.document.Position;
import org.jspecify.annotations.Nullable;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringReader;
import java.io.StringWriter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Reconstructs the table and cache format shared by the two legacy streams.
 */
abstract class LegacyStreamDecoder
{
    /* Cache slots are one-based on disk, including slots for scalars and booleans. */
    private final ArrayList<Object> cache = new ArrayList<>();

    private static DocumentSet toDocumentSet(Table root) throws IOException
    {
        /* Restore set preferences, including search text saved as a list in older files. */
        DocumentSet ds = new DocumentSet();
        ds.setFileFormat(integer(root, "fileformat", 1));
        DocumentSetLoader.validateVersion(ds.getFileFormat());
        ds.setStatusBar(bool(root, "statusbar", true));
        ds.setFindText(searchText(root.get("findtext")));
        ds.setReplaceText(searchText(root.get("replacetext")));
        if (root.get("addons") != null)
        {
            /* Apply the same typed fields and preserve the same unknown paths as streamt. */
            LinkedHashMap<String, Object> addOns = new LinkedHashMap<String, Object>();
            copyAddOns(table(root.get("addons"), TableKind.TABLE), addOns, 0);
            StringWriter metadata = new StringWriter();
            new Dumper().dump(Map.of("addons", addOns), new PrintWriter(metadata));
            new Undumper().undump(ds, new BufferedReader(new StringReader(metadata.toString())));
        }
        if (root.get("menu") != null)
        {
            Table menu = table(root.get("menu"), TableKind.MENU);
            if (menu.get("accelerators") != null)
            {
                Table bindings = table(menu.get("accelerators"), TableKind.TABLE);
                for (Map.Entry<Object, Object> entry : bindings.entries.entrySet())
                    ds.getMenu().accelerators.put(string(entry.getKey()), string(entry.getValue()));
            }
        }

        /* Restore the ordered documents, using the saved table identity to select the current one. */
        Table documents = table(root.get("documents"), TableKind.TABLE);
        Table selected = table(root.get("current"), TableKind.DOCUMENT);
        ds.removeDocument(ds.getCurrentDocument());
        for (int index = 1; documents.get(index) != null; index++)
        {
            Table saved = table(documents.get(index), TableKind.DOCUMENT);
            Document document = ds.addDocument(documentName(saved, "Document " + index));
            readDocument(saved, document);
            if (saved == selected)
                ds.setCurrentDocument(document);
        }
        if (!ds
                .getDocuments()
                .contains(ds.getCurrentDocument()))
            throw new IOException("Invalid current document reference.");
        if (root.get("clipboard") != null)
        {
            Table saved = table(root.get("clipboard"), TableKind.DOCUMENT);
            Document clipboard = Document.createDetached(documentName(saved, "clipboard"));
            readDocument(saved, clipboard);
            ds.setClipboard(clipboard);
        }
        return ds;
    }

    /* Older files can omit a document name. */
    private static String documentName(Table saved, String fallback) throws IOException
    {
        Object name = saved.get("name");
        return name == null ? fallback : string(name);
    }

    private static void readDocument(Table saved, Document document) throws IOException
    {
        /* Lua stores cursor and mark coordinates one-based, with absent marks left unset. */
        if (saved.get("viewmode") != null)
            document.setViewMode(DumpFields.enumConstant(Document.ViewMode.class,
                    integer(saved, "viewmode", 0), "viewmode"));
        document.setMargin(integer(saved, "margin", document.getMargin()));
        document.setStickySelection(bool(saved, "sticky_selection", false));
        document.setCursor(new Position(integer(saved, "cp", 1) - 1, integer(saved, "cw", 1) - 1, integer(saved, "co", 1) - 1));
        int markParagraph = integer(saved, "mp", 0) - 1;
        int markWord = integer(saved, "mw", 0) - 1;
        int markOffset = integer(saved, "mo", 0) - 1;
        document.setMark(markParagraph < 0 ? null : new Position(markParagraph, markWord, markOffset));

        /* Old paragraphs refer to a style table; only its name is needed now. */
        if (saved.get(1) != null)
            document.paragraphs.clear();
        for (int index = 1; saved.get(index) != null; index++)
        {
            Table paragraph = table(saved.get(index), TableKind.PARAGRAPH);
            Object style = paragraph.get("style");
            if (style instanceof Table styleTable)
                style = styleTable.get("name");
            ArrayList<String> words = new ArrayList<String>();
            for (int word = 1; paragraph.get(word) != null; word++)
                words.add(string(paragraph.get(word)));
            document.paragraphs.add(DocumentSetLoader.paragraph(string(style), words));
        }
        DocumentSetLoader.finishDocument(document);
    }

    /* Translate add-on tables into the same string-keyed maps and scalar types as streamt. */
    private static void copyAddOns(Table source, Map<String, Object> target, int depth) throws IOException
    {
        if (depth >= 128)
            throw new IOException("Legacy add-on data is cyclic or nested too deeply.");
        for (Map.Entry<Object, Object> entry : source.entries.entrySet())
        {
            if (entry.getValue() instanceof Table child)
            {
                LinkedHashMap<String, Object> values = new LinkedHashMap<String, Object>();
                copyAddOns(child, values, depth + 1);
                target.put(entry
                        .getKey()
                        .toString(), values);
            }
            else if (entry.getValue() instanceof Integer value)
                target.put(entry
                        .getKey()
                        .toString(), value.longValue());
            else if (entry.getValue() != null)
                target.put(entry
                        .getKey()
                        .toString(), entry.getValue());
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

    static String string(@Nullable Object value) throws IOException
    {
        if (value instanceof String text)
            return text;
        throw new IOException("Expected a legacy string.");
    }

    private static Table table(@Nullable Object value, TableKind kind) throws IOException
    {
        if (value instanceof Table table && table.kind == kind)
            return table;
        throw new IOException("Expected a legacy table of kind " + kind + ".");
    }

    /* Delegate token, count and end-of-stream reading to the selected encoding. */
    abstract @Nullable Object readToken(int depth) throws IOException;

    abstract int readCount() throws IOException;

    abstract boolean hasTrailingData() throws IOException;

    /* Decode and check the complete stream before translating its object graph. */
    final DocumentSet readDocumentSet() throws IOException
    {
        Table root = table(readValue(0), TableKind.DOCUMENT_SET);
        if (hasTrailingData())
            throw new IOException("Unexpected data after the legacy document set.");
        return toDocumentSet(root);
    }

    /* Bound the recursion for damaged files. */
    final @Nullable Object readValue(int depth) throws IOException
    {
        if (depth >= 128)
            throw new IOException("Legacy document data is nested too deeply.");
        return readToken(depth);
    }

    /* Allocate a cache slot before populating a table, so references can point back to it. */
    final Object readTable(TableKind kind, int depth) throws IOException
    {
        Table table = new Table(kind, new LinkedHashMap<>());
        int slot = cache.size();
        remember(table);
        int count = readCount();
        for (int index = 0; index < count; index++)
            table.entries.put(index + 1, readValue(depth));

        /* Lua terminates the keyed part on nil or false. */
        Object key;
        while ((key = readValue(depth)) != null && !Boolean.FALSE.equals(key))
        {
            if (!(key instanceof String || key instanceof Integer || key instanceof Boolean))
                throw new IOException("Invalid legacy document table key.");
            table.entries.put(key, readValue(depth));
        }

        /* Replace the old word object in its original cache slot. */
        if (kind == TableKind.WORD)
        {
            String text = string(table.get("text"));
            cache.set(slot, text);
            return text;
        }
        return table;
    }

    final Object remember(Object value)
    {
        cache.add(value);
        return value;
    }

    final Object readReference(int index) throws IOException
    {
        if (index <= 0 || index > cache.size())
            throw new IOException("Invalid legacy document cache reference " + index + ".");
        return cache.get(index - 1);
    }

    /* Class tags are independent of their representation in either stream. */
    enum TableKind
    {
        TABLE, DOCUMENT_SET, DOCUMENT, PARAGRAPH, WORD, MENU
    }

    /* Retain object identity independently of table contents, which can reference other tables. */
    private record Table(TableKind kind, Map<Object, Object> entries)
    {
        @Nullable Object get(Object key)
        {
            return entries.get(key);
        }
    }
}
