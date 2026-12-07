package com.cowlark.wordgrinder.teavm;

import com.cowlark.wordgrinder.BuildInfo;
import org.teavm.extension.spi.resources.ResourcesPolicy;
import java.util.ArrayList;
import java.util.Collection;

/**
 * Includes resources needed by the native runtime.
 */
public final class WordGrinderResourcesPolicy implements ResourcesPolicy
{
    @Override
    public String[] supplyResources(Collection<? extends String> availableClassNames)
    {
        /* Include CommonMark's entity table and the Windows dictionaries when used. */
        ArrayList<String> resources = new ArrayList<String>();
        if (availableClassNames.contains("org.commonmark.internal.util.Html5Entities"))
            resources.add("org/commonmark/internal/util/entities.txt");
        if (BuildInfo.WINDOWS && availableClassNames.contains(
                "com.cowlark.wordgrinder.app.spillchocker.SpellcheckerAddon"))
        {
            resources.add("extras/british.dictionary.gz");
            resources.add("extras/american-canadian.dictionary.gz");
        }
        return resources.toArray(String[]::new);
    }
}
