package com.cowlark.wordgrinder.settings;

import com.cowlark.wordgrinder.fileio.Dumpable;

/**
 * Add-on settings shared by the documents in a set.
 */
public class DocumentSetSettings
{
    /* Use the add-on names stored in Lua document files. */
    @Dumpable public final AutosaveDocumentSetSettings autosave = new AutosaveDocumentSetSettings();
    @Dumpable public final HtmlExportDocumentSetSettings htmlexport = new HtmlExportDocumentSetSettings();
    @Dumpable public final ScrapbookDocumentSetSettings scrapbook = new ScrapbookDocumentSetSettings();
    @Dumpable public final SmartQuotesDocumentSetSettings smartquotes = new SmartQuotesDocumentSetSettings();
    @Dumpable public final SpillchockerDocumentSetSettings spellchecker = new SpillchockerDocumentSetSettings();
    @Dumpable public final StatusbarPageCountDocumentSetSettings pagecount = new StatusbarPageCountDocumentSetSettings();
}
