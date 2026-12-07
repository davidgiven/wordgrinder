package com.cowlark.wordgrinder.app.spillchocker;

import com.cowlark.wordgrinder.BuildInfo;
import com.cowlark.wordgrinder.fileio.DumpableValue;

/**
 * Identifies a bundled word list or a dictionary read from the filesystem.
 */
public enum DictionarySource
{
    @DumpableValue(1) BRITISH("/extras/british.dictionary.gz"),
    @DumpableValue(2) AMERICAN_CANADIAN("/extras/american-canadian.dictionary.gz"),
    @DumpableValue(3) EXTERNAL(BuildInfo.DEFAULT_DICTIONARY_PATH);

    /* Store the resource path or default filesystem path. */
    private final String path;

    DictionarySource(String path)
    {
        this.path = path;
    }

    public String path()
    {
        return path;
    }
}
