package com.cowlark.wordgrinder.app.spillchocker;

import com.cowlark.wordgrinder.fileio.Dumpable;
import org.jspecify.annotations.Nullable;

/**
 * Settings stored in globalSettings; field names match the Lua save format.
 */
public class SpillchockerGlobalSettings
{
    /* Platform configuration supplies the default path when available. */
    @Dumpable
    public @Nullable String filename;

    /* Leave the source unset to use the platform default. */
    @Dumpable
    public @Nullable DictionarySource source = null;
}
