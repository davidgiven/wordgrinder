/* © 2008 David Given.
 * WordGrinder is licensed under the MIT open source licence. See the COPYING
 * file in this distribution for the full text.
 */
package com.cowlark.wordgrinder.ui;

import com.cowlark.wordgrinder.ui.BrowserWidget.Item;
import com.cowlark.wordgrinder.ui.Widget.Action;
import com.cowlark.wordgrinder.utils.Injector.Inject;
import com.google.common.collect.ImmutableList;
import org.jspecify.annotations.Nullable;
import java.io.File;
import java.io.IOException;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;

import static com.cowlark.wordgrinder.ui.BrowserWidget.itemOf;

/**
 * Opens or saves a file through the directory browser from browser.lua.
 */
public final class FileBrowser
{
    private final Ui ui;
    private final Browser browser;

    /* Track navigation locally so relative paths and completion use the displayed directory. */
    private File directory = new File(".").getAbsoluteFile();

    @Inject
    public FileBrowser(Ui ui, Browser browser)
    {
        this.ui = ui;
        this.browser = browser;
    }

    /**
     * Returns an absolute filename, or null if the browser was cancelled.
     */
    public @Nullable String run(String title, String message, boolean saving)
    {
        return run(title, message, saving, null, null);
    }

    /**
     * Opens the browser with an optional initial filename and backdrop redraw.
     */
    public @Nullable String run(String title, String message, boolean saving, @Nullable String defaultName,
            @Nullable Runnable redraw)
    {
        return run(title, message, saving, defaultName, redraw, "");
    }

    /**
     * Chooses a save destination and applies the extension before confirming an overwrite.
     */
    public @Nullable String runForSave(String title, String message, String extension, Runnable redraw)
    {
        return runForSave(title, message, null, extension, redraw);
    }

    /**
     * Chooses a save destination with an initial filename.
     */
    public @Nullable String runForSave(String title, String message, @Nullable String defaultName,
            String extension, Runnable redraw)
    {
        return run(title, message, true, defaultName, redraw, extension);
    }

    /**
     * Browses from a supplied directory and restores the normal browser location afterwards.
     */
    public @Nullable String runFromDirectory(File initialDirectory, String title, String message, boolean saving,
            String extension, Runnable redraw)
    {
        File previous = directory;
        directory = initialDirectory;
        try
        {
            return run(title, message, saving, null, redraw, extension);
        }
        finally
        {
            directory = previous;
        }
    }

    /* Resolve the browsing directory before accepting a filename. */
    private @Nullable String run(String title, String message, boolean saving, @Nullable String defaultName,
            @Nullable Runnable redraw, String extension)
    {
        try
        {
            directory = directory.getCanonicalFile();
            return chooseFile(title, message, saving, defaultName, redraw, extension);
        }
        catch (IOException e)
        {
            showMessage("Directory inaccessible", "The current directory could not be accessed: " + e.getMessage(),
                    redraw);
            return null;
        }
    }

    /* Reopen the browser after navigating, declining an overwrite or correcting a filename. */
    private @Nullable String chooseFile(String title, String message, boolean saving, @Nullable String defaultName,
            @Nullable Runnable redraw, String extension) throws IOException
    {
        while (true)
        {
            File[] entries = directory.listFiles();
            if (entries == null)
            {
                showMessage("Directory inaccessible",
                        "The current directory could not be accessed: " + directory.getPath(), redraw);
                return null;
            }

            String name = browser.runInDirectory(title, directory.getPath(), message, items(entries),
                    directory, defaultName, redraw);
            defaultName = null;
            if (name == null)
                return null;
            if (name.isEmpty())
            {
                showMessage("File inaccessible", "Enter a filename.", redraw);
                continue;
            }

            /* The user has typed a drive specifier. Turn it into a path. */
            if (File.separatorChar == '\\' && name.matches("[A-Za-z]:"))
                name += "/";
            File file = new File(name);
            if (!file.isAbsolute())
                file = new File(directory, name);

            /* A directory selection changes the location displayed next. */
            if (file.isDirectory())
            {
                directory = file.getCanonicalFile();
                continue;
            }

            /* Apply the default extension before checking the actual destination. */
            if (saving && !extension.isEmpty() && file
                    .getName()
                    .indexOf('.') < 0)
            {
                name += extension;
                file = new File(file.getPath() + extension);
                if (file.isDirectory())
                {
                    showMessage("File inaccessible", "The file '" + name + "' is a directory.", redraw);
                    continue;
                }
            }

            boolean exists = file.exists();
            if (!saving && !exists)
            {
                showMessage("File inaccessible", "The file '" + name + "' could not be accessed.", redraw);
                continue;
            }
            if (saving && exists)
            {
                Boolean overwrite = confirmOverwrite(name, redraw);
                if (overwrite == null)
                    return null;
                if (!overwrite)
                    continue;
            }
            return file.getAbsolutePath();
        }
    }

    /* Hide dotfiles and list directories before files, each in filename order. */
    private ImmutableList<Item<String>> items(File[] entries)
    {
        String marker = ui
                .getScreen()
                .useUnicode() ? "◇ " : "* ";
        Arrays.sort(entries, Comparator.comparing(File::getName));
        ImmutableList.Builder<Item<String>> directories = ImmutableList.<Item<String>>builder();
        ImmutableList.Builder<Item<String>> files = ImmutableList.<Item<String>>builder();

        /* Keep a parent entry even when a directory contains no entries. */
        directories.add(itemOf("..", marker + "..", ".."));
        for (File entry : entries)
        {
            String name = entry.getName();
            if (name.startsWith(".") || !entry.exists())
                continue;
            if (entry.isDirectory())
                directories.add(itemOf(name, marker + name, name));
            else
                files.add(itemOf(name, "  " + name, name));
        }
        return directories
                .addAll(files.build())
                .build();
    }

    private void showMessage(String title, String message, @Nullable Runnable redraw)
    {
        messageForm(title, message, redraw)
                .setHelpText("press SPACE to continue")
                .on(" ", Action.CONFIRM)
                .run();
        if (redraw != null)
            redraw.run();
    }

    /* Distinguish declining an overwrite from cancelling the browser entirely. */
    private @Nullable Boolean confirmOverwrite(String name, @Nullable Runnable redraw)
    {
        boolean[] overwrite = {false};
        Form form = messageForm("Overwrite file?",
                "The file '" + name + "' already exists. Do you want to overwrite it?", redraw)
                .setHelpText("Y for yes, N for no, or ESCAPE to cancel")
                .on("n", Action.CONFIRM)
                .on("N", Action.CONFIRM);
        for (String key : List.of("y", "Y"))
            form.on(key, (dialogue, pressed) -> {
                overwrite[0] = true;
                return Action.CONFIRM;
            });
        boolean confirmed = form.run();
        if (redraw != null)
            redraw.run();
        return confirmed ? overwrite[0] : null;
    }

    /* Use the same wrapped message layout for errors and confirmations. */
    private Form messageForm(String title, String message, @Nullable Runnable redraw)
    {
        Form form = ui
                .newForm()
                .setTitle(title)
                .setHeight(2)
                .setStretchy(true)
                .add(new WrappedLabelWidget()
                        .setBounds(1, 1, -1, -3)
                        .setValue(message));
        if (redraw != null)
            form.setRedraw(redraw);
        return form;
    }
}
