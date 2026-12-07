/* © 2015 David Given.
 * WordGrinder is licensed under the MIT open source licence. See COPYING.
 */
package com.cowlark.wordgrinder.app.statusbar_wordcount;

import com.cowlark.wordgrinder.app.WordProcessor;
import com.cowlark.wordgrinder.eventbus.BuildStatusBarEvent;
import com.cowlark.wordgrinder.eventbus.EventBus;
import com.cowlark.wordgrinder.utils.Injector.Inject;
import com.cowlark.wordgrinder.utils.Injector.Provider;

/**
 * Shows the word count for the active document.
 */
public final class StatusbarWordCountAddon
{
    /* Build the status bar. */
    @Inject
    public StatusbarWordCountAddon(EventBus eventBus, Provider<WordProcessor> editor)
    {
        eventBus.addEventListener(BuildStatusBarEvent.class, event -> {
            int words = editor.get().getCurrentDocument().wordCount;
            event.fields.add(new BuildStatusBarEvent.Field(90, words + (words == 1 ? " word" : " words")));
        });
    }
}
