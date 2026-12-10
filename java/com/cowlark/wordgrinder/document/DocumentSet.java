package com.cowlark.wordgrinder.document;

import com.cowlark.wordgrinder.fileio.Dumpable;
import com.cowlark.wordgrinder.fileio.RemainingDumpables;
import com.cowlark.wordgrinder.settings.DocumentSetSettings;
import com.cowlark.wordgrinder.ui.MenuSettings;
import org.jspecify.annotations.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * The stored and transient state shared by the documents in a set.
 */
public class DocumentSet
{
    @Dumpable("addons") private final DocumentSetSettings settings = new DocumentSetSettings();
    @Dumpable private final List<Document> documents = new ArrayList<>();
    /* Keep lookup, change tracking and compiled search patterns in memory. */
    private final List<Document> documentView = Collections.unmodifiableList(documents);
    private final Map<String, Document> documentIndex = new LinkedHashMap<>();
    /* Store the document collection and its current selection. Match FILEFORMAT in config.py. */
    @Dumpable("fileformat") public int fileFormat = 8;
    @Dumpable public Document clipboard;
    /* Store per-set preferences, add-on state and the most recent search and replacement text. */
    @Dumpable public MenuSettings menu = new MenuSettings();
    @Dumpable("statusbar") public boolean statusBar = true;
    @Dumpable("findtext") public String findText;
    @Dumpable("replacetext") public String replaceText;

    /* Retain legacy and add-on metadata for which Java has no named fields. */
    @RemainingDumpables public Map<String, String> remaining = new LinkedHashMap<>();
    public boolean changed;
    public boolean justChanged;
    public List<Pattern> findPatterns;
    @Dumpable("name")
    private @Nullable String filename;
    @Dumpable("current") private Document currentDocument;

    /**
     * Starts with the blank main document selected and indexed by name.
     */
    public DocumentSet()
    {
        currentDocument = addDocument("main");
    }

    /* Read or replace the file associated with this set. */
    public @Nullable String getFilename()
    {
        return filename;
    }

    public void setFilename(@Nullable String filename)
    {
        this.filename = filename;
    }

    /* Read or replace the selected subdocument. */
    public Document getCurrentDocument()
    {
        return currentDocument;
    }

    public void setCurrentDocument(Document currentDocument)
    {
        this.currentDocument = currentDocument;
    }

    /* Access the settings shared by this document set's add-ons. */
    public DocumentSetSettings getSettings()
    {
        return settings;
    }

    /* Return a read-only view of the current document order. */
    public List<Document> getDocuments()
    {
        return documentView;
    }

    /* Append a blank subdocument and index it by name. */
    public Document addDocument(@Nullable String name)
    {
        return addDocument(name, new Document());
    }

    /* Attach an existing document, such as the result of an import. */
    public Document addDocument(@Nullable String name, Document document)
    {
        document.name = name;
        documents.add(document);
        documentIndex.putIfAbsent(name, document);
        return document;
    }

    /* Remove a document and return its former position, or -1 if it was absent. */
    public int removeDocument(Document document)
    {
        int index = documents.indexOf(document);
        if (index < 0)
            return -1;

        /* Preserve the lookup if an older set has another document with the same name. */
        documents.remove(index);
        String name = document.name;
        if (documentIndex.remove(name, document))
        {
            for (Document remaining : documents)
            {
                if (Objects.equals(name, remaining.name))
                {
                    documentIndex.put(name, remaining);
                    break;
                }
            }
        }
        return index;
    }

    /* Swap a document with a slot relative to its current position. */
    public boolean moveDocument(Document document, int offset)
    {
        int from = documents.indexOf(document);
        int to = from + offset;
        if (from < 0 || to < 0 || to >= documents.size() || to == from)
            return false;
        Collections.swap(documents, from, to);
        rebuildDocumentIndex();
        return true;
    }

    /* Apply a new name and refresh the lookup. */
    public void renameDocument(Document document, @Nullable String name)
    {
        document.name = name;
        rebuildDocumentIndex();
    }

    /* Refresh names after metadata is loaded, keeping the first of any duplicates. */
    public void rebuildDocumentIndex()
    {
        documentIndex.clear();
        for (Document document : documents)
            documentIndex.putIfAbsent(document.name, document);
    }

    /**
     * Finds the first document with the given name in document order.
     */
    public Optional<Document> findDocument(@Nullable String name)
    {
        return Optional.ofNullable(documentIndex.get(name));
    }

    /**
     * Marks a change to the saved document set, including its preferences.
     */
    public void touch()
    {
        changed = true;
        justChanged = true;
    }
}
