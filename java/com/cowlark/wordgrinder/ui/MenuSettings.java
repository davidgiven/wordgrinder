package com.cowlark.wordgrinder.ui;

import com.cowlark.wordgrinder.fileio.Dumpable;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Accelerator bindings stored for a document set.
 */
public class MenuSettings
{
    /* Distinguish a new set from one whose accelerators were all removed. */
    @Dumpable
    public boolean initialised;

    /* Store both shortcut-to-item and item-to-shortcut entries in the Lua save format. */
    @Dumpable
    public Map<String, String> accelerators = new LinkedHashMap<>();
}
