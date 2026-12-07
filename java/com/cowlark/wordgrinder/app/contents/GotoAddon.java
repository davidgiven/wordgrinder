/* © 2008 David Given.
 * WordGrinder is licensed under the MIT open source licence. See COPYING.
 */
package com.cowlark.wordgrinder.app.contents;

import com.cowlark.wordgrinder.app.AbstractEditorAction;
import com.cowlark.wordgrinder.app.WordProcessor;
import com.cowlark.wordgrinder.document.Word;
import com.cowlark.wordgrinder.ui.BrowserWidget;
import com.cowlark.wordgrinder.ui.FailedActionException;
import com.cowlark.wordgrinder.ui.LabelWidget;
import com.cowlark.wordgrinder.ui.VoidAction;
import com.cowlark.wordgrinder.ui.Widget;
import com.cowlark.wordgrinder.utils.Injector.Inject;
import com.google.common.collect.ImmutableList;
import java.util.Arrays;

import static com.cowlark.wordgrinder.ui.BrowserWidget.itemOf;

/**
 * The table of contents from goto.lua.
 */
public final class GotoAddon
{
    /* Open the heading browser for the active document. */
    public static final class GotoAction extends AbstractEditorAction implements VoidAction
    {
        @Inject
        public GotoAction(WordProcessor wordProcessor)
        {
            super(wordProcessor);
        }

        @Override
        public void execute() throws FailedActionException
        {
            /* Show progress while scanning the active document. */
            var ui = wordProcessor.ui();
            ui.immediateMessage("Scanning document...");
            var document = wordProcessor.getCurrentDocument();
            var headings = ImmutableList.<BrowserWidget.Item<Integer>>builder();
            int headingCount = 0;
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
                headings.add(itemOf(index, label.toString(), null));
                if (index <= document.cursorParagraph)
                    currentHeading = headingCount;
                headingCount++;
            }

            /* Give a message when the document has no headings to jump to. */
            Runnable redraw = this::redrawNow;
            if (headingCount == 0)
            {
                ui.showModalMessage("No contents available",
                        "You must have some heading paragraphs in your document to use the table of contents.", redraw);
                queueAsyncRedraw();
                throw new FailedActionException();
            }

            /* Start at the closest preceding heading, or the first heading before any selection. */
            var browser = new BrowserWidget<Integer>()
                    .setBounds(1, 2, -1, -1)
                    .setData(headings.build())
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
            var selected = browser.getSelectedItem();
            if (confirmed && selected != null)
            {
                document.cursorParagraph = selected.data();
                document.cursorWord = 0;
                document.cursorOffset = 0;
            }
            queueAsyncRedraw();
            if (!confirmed || selected == null)
                throw new FailedActionException();
        }
    }
}
