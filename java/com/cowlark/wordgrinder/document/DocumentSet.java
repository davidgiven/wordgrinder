package com.cowlark.wordgrinder.document;

import com.cowlark.wordgrinder.fileio.Dumpable;
import com.cowlark.wordgrinder.fileio.RemainingDumpables;
import com.cowlark.wordgrinder.settings.DocumentSetSettings;
import com.cowlark.wordgrinder.ui.MenuSettings;
import java.util.ArrayList;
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
    @Dumpable("addons") public final DocumentSetSettings addOns = new DocumentSetSettings();
    /* Store the document collection and its current selection. Match FILEFORMAT in config.py. */
    @Dumpable("fileformat") public int fileFormat = 8;
    @Dumpable public String name;
    @Dumpable public List<Document> documents = new ArrayList<>();
    @Dumpable public Document current;
    @Dumpable public Document clipboard;
    /* Store per-set preferences, add-on state and the most recent search and replacement text. */
    @Dumpable public MenuSettings menu = new MenuSettings();
    @Dumpable("statusbar") public boolean statusBar = true;
    @Dumpable("findtext") public String findText;
    @Dumpable("replacetext") public String replaceText;

    /* Retain legacy and add-on metadata for which Java has no named fields. */
    @RemainingDumpables public Map<String, String> remaining = new LinkedHashMap<>();

    /* Keep lookup, change tracking and compiled search patterns in memory. */
    public Map<String, Document> documentIndex = new LinkedHashMap<>();
    public boolean changed;
    public boolean justChanged;
    public List<Pattern> findPatterns;

    /**
     * Starts with the blank main document selected and indexed by name.
     */
    public DocumentSet()
    {
        current = new Document();
        current.name = "main";
        documents.add(current);
        documentIndex.put(current.name, current);
    }

    /**
     * Finds the first document with the given name in document order.
     */
    public Optional<Document> findDocument(String name)
    {
        return documents
                .stream()
                .filter(document -> Objects.equals(name, document.name))
                .findFirst();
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
