package com.cowlark.wordgrinder.teavm;

import java.util.Collection;
import org.teavm.extension.spi.resources.ResourcesPolicy;

/**
 * Includes CommonMark's entity table when entity decoding is reachable.
 */
public final class CommonMarkResourcesPolicy implements ResourcesPolicy
{
    @Override
    public String[] supplyResources(Collection<? extends String> availableClassNames)
    {
        return availableClassNames.contains("org.commonmark.internal.util.Html5Entities")
                ? new String[]{"org/commonmark/internal/util/entities.txt"}
                : new String[0];
    }
}
