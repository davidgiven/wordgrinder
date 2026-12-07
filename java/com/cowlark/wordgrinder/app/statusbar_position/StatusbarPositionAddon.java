/* © 2015 David Given.
 * WordGrinder is licensed under the MIT open source licence. See COPYING.
 */
package com.cowlark.wordgrinder.app.statusbar_position;

import com.cowlark.wordgrinder.app.WordProcessor;
import com.cowlark.wordgrinder.document.Document;
import com.cowlark.wordgrinder.eventbus.BuildStatusBarEvent;
import com.cowlark.wordgrinder.eventbus.EventBus;
import com.cowlark.wordgrinder.utils.Injector.Inject;
import com.cowlark.wordgrinder.utils.Injector.Provider;

/**
 * Shows the active paragraph's style and position in the document.
 */
public final class StatusbarPositionAddon
{
    /* Build the status bar. */
    @Inject
    public StatusbarPositionAddon(EventBus eventBus, Provider<WordProcessor> editor)
    {
        eventBus.addEventListener(BuildStatusBarEvent.class, event -> {
            Document document = editor.get().getCurrentDocument();
            int index = document.cursorParagraph;
            String style = document.paragraphs
                    .get(index)
                    .style();
            String position = style + ": " + (index + 1) + "/" + document.paragraphs.size();
            event.fields.add(new BuildStatusBarEvent.Field(100, position));
        });
    }
}
