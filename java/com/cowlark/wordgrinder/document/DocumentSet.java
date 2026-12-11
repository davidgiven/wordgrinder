package com.cowlark.wordgrinder.document;

import com.cowlark.wordgrinder.fileio.Dumpable;
import com.cowlark.wordgrinder.fileio.RemainingDumpables;
import com.cowlark.wordgrinder.settings.DocumentSetSettings;
import com.cowlark.wordgrinder.ui.MenuSettings;
import lombok.Getter;
import lombok.Setter;
import org.jspecify.annotations.Nullable;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;

/**
 * The stored and transient state shared by the documents in a set.
 */
public class DocumentSet
{
    @Dumpable("addons") @Getter private final DocumentSetSettings settings = new DocumentSetSettings();
    @Dumpable private final List<Document> documents = new ArrayList<>();
    @Dumpable("fileformat") @Getter @Setter private int fileFormat = 8;
    @Dumpable @Getter @Setter private @Nullable Document clipboard;
    @Dumpable @Getter @Setter private MenuSettings menu = new MenuSettings();
    @Dumpable("statusbar") @Getter @Setter private boolean statusBar = true;
    @Dumpable("findtext") @Getter private @Nullable String findText;
    @Dumpable("replacetext") @Getter @Setter private @Nullable String replaceText;
    @Dumpable("name") @Getter @Setter private @Nullable String filename;
    @Dumpable("current") @Setter @Getter private Document currentDocument;

    /* Retain legacy and add-on metadata for which Java has no named fields. */
    @RemainingDumpables public Map<String, String> remaining = new LinkedHashMap<>();

    /* Keep lookup, change tracking and compiled search patterns in memory. */
    private final List<Document> documentView = Collections.unmodifiableList(documents);
    private final Map<String, Document> documentIndex = new LinkedHashMap<>();
    @Getter @Setter private boolean changed;
    @Getter @Setter private boolean justChanged;
    @Getter @Setter private @Nullable List<Pattern> findPatterns;

    /**
     * Starts with the blank main document selected and indexed by name.
     */
    public DocumentSet()
    {
        currentDocument = addDocument("main");
    }

    /* Discard any patterns compiled for the previous query. */
    public void setFindText(@Nullable String findText)
    {
        this.findText = findText;
        findPatterns = null;
    }

    /* Return a read-only view of the current document order. */
    public List<Document> getDocuments()
    {
        return documentView;
    }

    /* Append a blank subdocument and index it by name. */
    public Document addDocument(String name)
    {
        return attachDocument(new Document(name));
    }

    /* Attach an existing document, such as the result of an import. */
    public Document addDocument(String name, Document document)
    {
        document.setName(name);
        return attachDocument(document);
    }

    /* Keep the first document in the index when names are duplicated. */
    private Document attachDocument(Document document)
    {
        documents.add(document);
        documentIndex.putIfAbsent(document.getName(), document);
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
        String name = document.getName();
        if (documentIndex.remove(name, document))
        {
            for (Document remaining : documents)
            {
                if (name.equals(remaining.getName()))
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
    public void renameDocument(Document document, String name)
    {
        document.setName(name);
        rebuildDocumentIndex();
    }

    /* Refresh names after metadata is loaded, keeping the first of any duplicates. */
    public void rebuildDocumentIndex()
    {
        documentIndex.clear();
        for (Document document : documents)
            documentIndex.putIfAbsent(document.getName(), document);
    }

    /**
     * Finds the first document with the given name in document order.
     */
    public Optional<Document> findDocument(String name)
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
