/* © 2020 David Given.
 * WordGrinder is licensed under the MIT open source licence. See COPYING.
 */
package com.cowlark.wordgrinder.app.recents;

import com.cowlark.wordgrinder.app.FileIO.LoadDocumentSetAction;
import com.cowlark.wordgrinder.app.WordProcessor;
import com.cowlark.wordgrinder.document.GlobalSettings;
import com.cowlark.wordgrinder.eventbus.DocumentLoadedEvent;
import com.cowlark.wordgrinder.eventbus.EventBus;
import com.cowlark.wordgrinder.nativeinterface.System;
import com.cowlark.wordgrinder.ui.Action;
import com.cowlark.wordgrinder.ui.Menu;
import com.cowlark.wordgrinder.ui.Menu.Item;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashSet;
import java.util.List;

/**
 * Keeps the most recently loaded named document sets available across sessions.
 */
public final class RecentsAddon
{
    /* Lua uses the menu keys 1 through 9. */
    private static final int LIMIT = 9;

    public static void register(EventBus eventBus, WordProcessor wordProcessor, GlobalSettings settings, System system)
    {
        eventBus.addEventListener(DocumentLoadedEvent.class, event -> {
            /* Ignore unnamed sets and put the newly loaded filename first. */
            String filename = wordProcessor.getDocumentSet().name;
            if (filename == null || filename.isEmpty())
                return;
            LinkedHashSet<String> filenames = new LinkedHashSet<String>();
            filenames.add(filename);
            filenames.addAll(settings.recents);
            settings.recents.clear();
            for (String recent : filenames)
            {
                if (settings.recents.size() == LIMIT)
                    break;
                if (recent != null && !recent.isEmpty())
                    settings.recents.add(recent);
            }

            /* Keep the list available in this session if saving preferences fails. */
            try
            {
                settings.saveGlobalSettings(system.getConfigDirectory());
            }
            catch (IOException | IllegalArgumentException e)
            {
                wordProcessor.nonmodalMessage("Could not save recent documents: " + e.getMessage());
            }
        });
    }

    /**
     * Rebuilds the submenu from the saved paths in most-recent-first order.
     */
    public static void refreshMenu(Menu menu, List<String> filenames)
    {
        /* Number recent paths in most-recent-first order and show their leaf names. */
        ArrayList<Item> recentDocuments = new ArrayList<Item>();
        for (String filename : new LinkedHashSet<>(filenames))
        {
            if (recentDocuments.size() == LIMIT)
                break;
            if (filename == null || filename.isEmpty())
                continue;
            /* Keep an item's accelerator attached to its path as the list moves. */
            String id = "FR-" + Base64
                    .getUrlEncoder()
                    .withoutPadding()
                    .encodeToString(filename.getBytes(StandardCharsets.UTF_8));
            recentDocuments.add(Item
                    .builder(id, new File(filename).getName())
                    .setKey(Integer.toString(recentDocuments.size() + 1))
                    .setAction(() -> Action
                            .of(LoadDocumentSetAction.class)
                            .execute(filename))
                    .build());
        }
        menu.replace("Recent documents", recentDocuments);
    }
}
