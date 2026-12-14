/* © 2008 David Given.
 * WordGrinder is licensed under the MIT open source licence. See the COPYING
 * file in this distribution for the full text.
 */
package com.cowlark.wordgrinder.ui;

import com.cowlark.wordgrinder.nativeinterface.Screen;
import com.cowlark.wordgrinder.ui.BrowserWidget.Item;
import com.cowlark.wordgrinder.ui.Widget.Action;
import com.cowlark.wordgrinder.utils.Injector.Inject;
import com.google.common.collect.ImmutableList;
import org.jspecify.annotations.Nullable;
import java.io.File;
import java.util.ArrayList;
import java.util.List;

import static java.lang.Math.max;
import static java.lang.Math.min;

/**
 * A modal browser with an editable selection translated from BrowserForm in browser.lua.
 */
public final class Browser
{
    private static final boolean WINDOWS = File.separatorChar == '\\';

    private final Ui ui;
    private final Screen screen;

    @Inject
    public Browser(Ui ui)
    {
        this.ui = ui;
        screen = ui.getScreen();
    }

    /**
     * Runs the browser and returns the confirmed filename, or null on cancellation.
     */
    public @Nullable String run(String title, String topMessage, String bottomMessage, List<Item<String>> items)
    {
        return run(title, topMessage, bottomMessage, items, null);
    }

    /**
     * Runs the browser with a callback to repaint the screen behind it and after it closes.
     */
    public @Nullable String run(String title, String topMessage, String bottomMessage, List<Item<String>> items,
            @Nullable Runnable redraw)
    {
        return runInDirectory(title,
                topMessage,
                bottomMessage,
                ImmutableList.copyOf(items),
                new File("."),
                null,
                redraw);
    }

    /* Resolve completion relative to the directory presented by the caller. */
    @Nullable String runInDirectory(String title, String topMessage, String bottomMessage, ImmutableList<Item<String>> items,
            File directory, @Nullable String initialValue, @Nullable Runnable redraw)
    {
        /* Keep typing focus in the text field while the browser tracks the selected item. */
        BrowserWidget<String> browser = new BrowserWidget<String>()
                .setBounds(1, 2, -1, -5)
                .setFocusable(false)
                .setData(items);
        int promptWidth = screen.getStringWidth(bottomMessage);
        TextFieldWidget text = new TextFieldWidget()
        {
            /* Only fired if changed by the text field. */
            @Override
            public Action changed()
            {
                String value = getValue();
                if (value.isEmpty())
                    return Action.NOP;
                for (int index = 0; index < items.size(); index++)
                {
                    String key = items
                            .get(index)
                            .key();
                    if (key != null && key.regionMatches(WINDOWS, 0, value, 0, value.length()))
                    {
                        browser
                                .setCursor(index)
                                .draw();
                        break;
                    }
                }
                return Action.NOP;
            }
        }.setBounds(promptWidth + 3, -3, -1, -2);
        String initialText = initialValue != null ? initialValue : items.isEmpty() ? "" : items
                .getFirst()
                .data();
        text
                .setValue(initialText)
                .setTransientValue(true);

        /* Build the large browser form and bind confirmation and parent navigation. */
        Form form = ui
                .newForm()
                .setTitle(title)
                .setHelpText("RETURN to confirm, ESCAPE to cancel, CTRL+P to go to parent dir")
                .add(new LabelWidget()
                        .setBounds(1, 1, -1, 1)
                        .setValue(topMessage))
                .add(text)
                .add(browser)
                .add(new LabelWidget()
                        .setBounds(1, -3, promptWidth + 1, -3)
                        .setValue(bottomMessage))
                .add(new LabelWidget()
                        .setBounds(1, -1, -1, -1)
                        .setValue(WINDOWS
                                ? "enter a path or drive letter ('c:') to go there; TAB completes"
                                : "enter a path to go there; TAB completes"))
                .onEnter(Action.CONFIRM)
                .on("KEY_^P", (dialogue, key) -> {
                    text.setValue("..");
                    return Action.CONFIRM;
                });
        if (redraw != null)
            form.setRedraw(redraw);

        /* Navigation copies the current browser item into the transient filename field. */
        for (String key : List.of("KEY_UP", "KEY_DOWN", "KEY_PGDN", "KEY_PGUP"))
        {
            form.on(key, (dialogue, pressed) -> {
                if (items.isEmpty())
                    return Action.NOP;
                Action action = browser.getKeybinding(pressed)
                        .apply(pressed);
                @Nullable Item<String> selected = browser.getSelectedItem();
                if (selected == null)
                    return action;
                String value = selected.data();
                text
                        .setValue(value)
                        .setCursor(value.length())
                        .setOffset(0)
                        .setTransientValue(true)
                        .draw();
                return action;
            });
        }

        /* Keep completion candidates visible until the next input event. */
        for (String key : List.of("KEY_TAB", "KEY_^I"))
        {
            form.on(key, (dialogue, pressed) -> {
                String value = autocomplete(directory, text.getValue(), text.getRealx1() - 1, text.getRealx2() - 1, text.getRealy1());
                text
                        .setValue(value)
                        .setCursor(value.length())
                        .setOffset(0)
                        .setTransientValue(false)
                        .draw();
                dialogue.invalidate();
                return Action.NOP;
            });
        }

        boolean confirmed = form.run();
        if (redraw != null)
            redraw.run();
        return confirmed ? text.getValue() : null;
    }

    /* Complete a filename relative to its typed directory, or to the current directory. */
    private String autocomplete(File base, String filename, int x1, int x2, int y)
    {
        int separator = filename.lastIndexOf('/');
        if (WINDOWS)
            separator = max(separator, filename.lastIndexOf('\\'));
        String directory = filename.substring(0, separator + 1);
        String leaf = filename.substring(separator + 1);
        File parent = new File(directory);
        if (!parent.isAbsolute())
            parent = new File(base, directory);
        String[] names = parent.list();
        if (names == null)
            return filename;

        /* Append a slash to directories so another Tab can complete their contents. */
        ArrayList<String> candidates = new ArrayList<String>();
        for (String name : names)
            if (name.regionMatches(WINDOWS, 0, leaf, 0, leaf.length()))
                candidates.add(new File(parent, name).isDirectory() ? name + "/" : name);
        if (candidates.isEmpty())
            return filename;
        String prefix = directory.equals("./") ? "" : directory;

        /* Only one candidate. Match it. */
        if (candidates.size() == 1)
            return prefix + candidates.getFirst();

        /* Does the longest common prefix advance the filename? If so, return it. */
        String common = candidates.getFirst();
        for (String candidate : candidates)
        {
            while (!candidate.regionMatches(WINDOWS, 0, common, 0, common.length()))
                common = common.substring(0, common.offsetByCodePoints(common.length(), -1));
        }
        if (common.length() > leaf.length())
            return prefix + common;

        /* Display the autocompletion list to the user. */
        int width = x2 - x1;
        int height = min(y - 1, candidates.size());
        if (width > 0 && height > 0)
        {
            ui.drawBox(x1, y - 1 - height, width, height);
            for (int index = 0; index < height; index++)
                screen.write(x1 + 1, y - 1 - index, screen.getBoundedString(candidates.get(index), width));
        }
        return filename;
    }
}
