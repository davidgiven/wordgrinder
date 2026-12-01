package com.cowlark.wordgrinder.app.scrapbook;

import com.cowlark.wordgrinder.fileio.Dumpable;

/**
 * Settings stored in documentSet.addons; field names match the Lua save format.
 */
public class ScrapbookDocumentSetSettings
{
    /* Initialise the defaults used when registering the Lua addon. */
    @Dumpable
    public String document = "Scrapbook";
    @Dumpable
    public boolean timestamp = true;
    @Dumpable
    public String pattern = "Item from '%N' at %T:";
}
