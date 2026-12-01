package com.cowlark.wordgrinder.app.statusbar_pagecount;

import com.cowlark.wordgrinder.fileio.Dumpable;

/**
 * Settings stored in documentSet.addons; field names match the Lua save format.
 */
public class StatusbarPageCountDocumentSetSettings
{
    /* Initialise the defaults used when registering the Lua addon. */
    @Dumpable
    public boolean enabled = false;
    @Dumpable
    public int wordsperpage = 250;
}
