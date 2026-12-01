package com.cowlark.wordgrinder.app.directories;

import com.cowlark.wordgrinder.fileio.Dumpable;
import java.nio.file.Path;
import org.jspecify.annotations.Nullable;

/**
 * Settings stored in globalSettings; field names match the Lua save format.
 */
public class DirectoriesGlobalSettings
{
    /* Platform configuration supplies the default path when available. */
    @Dumpable
    public @Nullable String templates;
    @Dumpable
    public @Nullable String autosaves;

    /**
     * Returns the Lua default for an unsupplied template directory.
     */
    public static String defaultTemplates(String configDirectory)
    {
        return Path
                .of(configDirectory)
                .resolve("templates")
                .toString();
    }
}
