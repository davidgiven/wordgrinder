/* © 2020 David Given.
 * WordGrinder is licensed under the MIT open source licence. See COPYING.
 */
package com.cowlark.wordgrinder.app;

import com.cowlark.wordgrinder.app.FileActions.LoadDocumentSetAction;
import com.cowlark.wordgrinder.eventbus.DocumentLoadedEvent;
import com.cowlark.wordgrinder.eventbus.EventBus;
import com.cowlark.wordgrinder.nativeinterface.System;
import com.cowlark.wordgrinder.settings.GlobalSettings;
import com.cowlark.wordgrinder.ui.Action;
import com.cowlark.wordgrinder.ui.Menu;
import com.cowlark.wordgrinder.ui.Menu.Item;
import com.cowlark.wordgrinder.utils.Injector.Inject;
import com.cowlark.wordgrinder.utils.Injector.Provider;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashSet;

/**
 * Keeps the most recently loaded named document sets available across sessions.
 */
public final class RecentsAddon
{
    /* Lua uses the menu keys 1 through 9. */
    private static final int LIMIT = 9;

    private final GlobalSettings settings;

    @Inject
    public RecentsAddon(EventBus eventBus, Provider<WordProcessor> editor, GlobalSettings settings, System system)
    {
        this.settings = settings;
        eventBus.addEventListener(DocumentLoadedEvent.class, event -> {
            /* Ignore unnamed sets and put the newly loaded filename first. */
            String filename = editor
                    .get()
                    .getDocumentSet()
                    .getFilename();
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
                editor
                        .get()
                        .nonmodalMessage("Could not save recent documents: " + e.getMessage());
            }
        });
    }

    /**
     * Rebuilds the submenu from the saved paths in most-recent-first order.
     */
    public void refreshMenu(Menu menu)
    {
        /* Number recent paths in most-recent-first order and show their leaf names. */
        ArrayList<Item> recentDocuments = new ArrayList<Item>();
        for (String filename : new LinkedHashSet<>(settings.recents))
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
