package com.cowlark.wordgrinder.document;

import com.cowlark.wordgrinder.app.autosave.AutosaveDocumentSetSettings;
import com.cowlark.wordgrinder.app.htmlexport.HtmlExportDocumentSetSettings;
import com.cowlark.wordgrinder.app.scrapbook.ScrapbookDocumentSetSettings;
import com.cowlark.wordgrinder.app.smartquotes.SmartQuotesDocumentSetSettings;
import com.cowlark.wordgrinder.app.spillchocker.SpillchockerDocumentSetSettings;
import com.cowlark.wordgrinder.app.statusbar_pagecount.StatusbarPageCountDocumentSetSettings;
import com.cowlark.wordgrinder.fileio.Dumpable;

/**
 * Add-on settings shared by the documents in a set.
 */
public class DocumentSetAddOns
{
    /* Use the add-on names stored in Lua document files. */
    @Dumpable
    public final AutosaveDocumentSetSettings autosave = new AutosaveDocumentSetSettings();
    @Dumpable
    public final HtmlExportDocumentSetSettings htmlexport = new HtmlExportDocumentSetSettings();
    @Dumpable
    public final ScrapbookDocumentSetSettings scrapbook = new ScrapbookDocumentSetSettings();
    @Dumpable
    public final SmartQuotesDocumentSetSettings smartquotes = new SmartQuotesDocumentSetSettings();
    @Dumpable
    public final SpillchockerDocumentSetSettings spellchecker = new SpillchockerDocumentSetSettings();
    @Dumpable
    public final StatusbarPageCountDocumentSetSettings pagecount = new StatusbarPageCountDocumentSetSettings();
}
