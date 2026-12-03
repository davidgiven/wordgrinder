package com.cowlark.wordgrinder.teavm;

import com.cowlark.wordgrinder.BuildInfo;
import java.util.ArrayList;
import java.util.Collection;
import org.teavm.extension.spi.resources.ResourcesPolicy;

/** Includes resources needed by the native runtime. */
public final class WordGrinderResourcesPolicy implements ResourcesPolicy
{
    @Override
    public String[] supplyResources(Collection<? extends String> availableClassNames)
    {
        /* Include CommonMark's entity table and the Windows default dictionary when used. */
        var resources = new ArrayList<String>();
        if (availableClassNames.contains("org.commonmark.internal.util.Html5Entities"))
            resources.add("org/commonmark/internal/util/entities.txt");
        if (BuildInfo.WINDOWS && availableClassNames.contains("com.cowlark.wordgrinder.app.spillchocker.SpellcheckerAddon"))
        {
            resources.add("extras/british.dictionary");
            resources.add("extras/american-canadian.dictionary");
        }
        return resources.toArray(String[]::new);
    }
}
