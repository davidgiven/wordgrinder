/* © 2008 David Given.
 * WordGrinder is licensed under the MIT open source licence. See COPYING.
 */
package com.cowlark.wordgrinder.app.contents;

import com.cowlark.wordgrinder.app.RedrawScreenAction;
import com.cowlark.wordgrinder.app.WordProcessor;
import com.cowlark.wordgrinder.document.Word;
import com.cowlark.wordgrinder.ui.Action;
import com.cowlark.wordgrinder.ui.BrowserWidget;
import com.cowlark.wordgrinder.ui.LabelWidget;
import com.cowlark.wordgrinder.ui.VoidAction;
import com.cowlark.wordgrinder.ui.Widget;
import com.cowlark.wordgrinder.utils.Injector.Inject;
import java.util.ArrayList;
import java.util.Arrays;

import static com.cowlark.wordgrinder.ui.Action.ActionResult.FAILED;
import static com.cowlark.wordgrinder.ui.Action.ActionResult.SUCCEEDED;

/**
 * The table of contents from goto.lua.
 */
public final class GotoAddon
{
    /* Open the heading browser for the active document. */
    public static final class GotoAction implements VoidAction
    {
        private final WordProcessor wordProcessor;

        @Inject
        public GotoAction(WordProcessor wordProcessor)
        {
            this.wordProcessor = wordProcessor;
        }

        @Override
        public ActionResult execute()
        {
            /* Show progress while scanning the active document. */
            var ui = wordProcessor.ui();
            ui.immediateMessage("Scanning document...");
            var document = wordProcessor.getCurrentDocument();
            var items = new ArrayList<BrowserWidget.Item>();
            int[] levelCounts = new int[4];
            int currentHeading = 0;
            for (int index = 0; index < document.paragraphs.size(); index++)
            {
                var paragraph = document.paragraphs.get(index);
                String style = paragraph.style();
                if (style.length() != 2 || style.charAt(0) != 'H')
                    continue;
                int level = style.charAt(1) - '1';
                if (level < 0 || level >= levelCounts.length)
                    continue;

                /* Subsections are local to their section, so reset the deeper counts. */
                levelCounts[level]++;
                Arrays.fill(levelCounts, level + 1, levelCounts.length, 0);
                var label = new StringBuilder();
                for (int count = 0; count <= level; count++)
                    label
                            .append(levelCounts[count])
                            .append('.');
                for (String word : paragraph.words())
                    label
                            .append(' ')
                            .append(Word.getWordText(word));
                items.add(new BrowserWidget.Item(Integer.toString(index), label.toString(), null));
                if (index <= document.cursorParagraph)
                    currentHeading = items.size() - 1;
            }

            /* Give a message when the document has no headings to jump to. */
            Runnable redraw = () -> Action
                    .of(RedrawScreenAction.class)
                    .execute();
            if (items.isEmpty())
            {
                ui.showModalMessage("No contents available",
                        "You must have some heading paragraphs in your document to use the table of contents.", redraw);
                wordProcessor.queueRedraw();
                return FAILED;
            }

            /* Start at the closest preceding heading, or the first heading before any selection. */
            var browser = new BrowserWidget()
                    .setBounds(1, 2, -1, -1)
                    .setData(items)
                    .setCursor(currentHeading);
            boolean confirmed = ui
                    .newForm()
                    .setTitle("Table of Contents")
                    .setStretchy(false)
                    .setRedraw(redraw)
                    .setHelpText("RETURN to select item, ESCAPE to cancel")
                    .on("KEY_RETURN", Widget.Action.CONFIRM)
                    .on("KEY_ENTER", Widget.Action.CONFIRM)
                    .add(new LabelWidget()
                            .setBounds(1, 1, -1, 1)
                            .setValue("Select heading to jump to:"))
                    .add(browser)
                    .run();

            /* Jump to the start of the selected paragraph and repaint the editor. */
            if (confirmed)
            {
                document.cursorParagraph = Integer.parseInt(items
                        .get(browser.cursor)
                        .data());
                document.cursorWord = 0;
                document.cursorOffset = 0;
            }
            wordProcessor.queueRedraw();
            return confirmed ? SUCCEEDED : FAILED;
        }
    }
}
