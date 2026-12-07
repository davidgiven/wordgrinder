/* © 2008 David Given.
 * WordGrinder is licensed under the MIT open source licence. See COPYING.
 */
package com.cowlark.wordgrinder.app.autosave;

import com.cowlark.wordgrinder.app.AbstractEditorAction;
import com.cowlark.wordgrinder.app.WordProcessor;
import com.cowlark.wordgrinder.document.DocumentSet;
import com.cowlark.wordgrinder.eventbus.DocumentLoadedEvent;
import com.cowlark.wordgrinder.eventbus.EventBus;
import com.cowlark.wordgrinder.eventbus.IdleEvent;
import com.cowlark.wordgrinder.fileio.DocumentSetSaver;
import com.cowlark.wordgrinder.nativeinterface.Screen;
import com.cowlark.wordgrinder.settings.AutosaveDocumentSetSettings;
import com.cowlark.wordgrinder.settings.GlobalSettings;
import com.cowlark.wordgrinder.ui.CheckboxWidget;
import com.cowlark.wordgrinder.ui.FailedActionException;
import com.cowlark.wordgrinder.ui.Form;
import com.cowlark.wordgrinder.ui.LabelWidget;
import com.cowlark.wordgrinder.ui.TextFieldWidget;
import com.cowlark.wordgrinder.ui.Ui;
import com.cowlark.wordgrinder.ui.VoidAction;
import com.cowlark.wordgrinder.ui.Widget;
import com.cowlark.wordgrinder.utils.Injector.Inject;
import com.cowlark.wordgrinder.utils.Injector.Provider;
import org.jspecify.annotations.Nullable;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static java.lang.Math.min;
import static java.lang.System.currentTimeMillis;

/**
 * Writes recovery copies of edited document sets during idle time.
 */
public final class AutosaveAddon
{
    /* Match the timestamp and substitution fields used by Lua. */
    private static final DateTimeFormatter TIMESTAMP = DateTimeFormatter.ofPattern("uuuu-MM-dd.HHmm", Locale.ROOT);
    private static final Pattern FIELDS = Pattern.compile("%([%fFtT])");
    private static final Pattern VALID_PATTERN = Pattern.compile("(?:[^%]|%[%fFtT])+");

    /* Reset the timer on load and check whether a recovery copy is due when idle. */
    @Inject
    public AutosaveAddon(EventBus eventBus, Provider<WordProcessor> editor, Ui ui, GlobalSettings globalSettings)
    {
        eventBus.addEventListener(DocumentLoadedEvent.class, event -> {
            DocumentSet ds = editor.get().getDocumentSet();
            ds.addOns.autosave.lastsaved = null;
            if (ds.name != null && ds.addOns.autosave.enabled)
                announce(editor.get(), ds.addOns.autosave);
        });
        eventBus.addEventListener(IdleEvent.class, event -> {
            DocumentSet ds = editor.get().getDocumentSet();
            AutosaveDocumentSetSettings settings = ds.addOns.autosave;
            if (!settings.enabled || !ds.changed || ds.name == null || settings.period <= 0)
                return;

            /* Start counting from the first idle event after an edit. */
            long now = currentTimeMillis() / 1000;
            if (settings.lastsaved == null)
                settings.lastsaved = now;
            if (now - settings.lastsaved < settings.period * 60L)
                return;

            /* Throttle retries and leave the active filename and dirty flags intact. */
            settings.lastsaved = now;
            try
            {
                Path original = Path
                        .of(ds.name)
                        .toAbsolutePath();
                Path recovery = recoveryPath(original, globalSettings.directories.autosaves, settings.pattern);
                if (original
                        .normalize()
                        .equals(recovery.normalize()) || (Files.exists(original) && Files.exists(recovery) && Files.isSameFile(
                        original,
                        recovery)))
                    throw new IOException("The autosave filename refers to the active document set.");

                ui.immediateMessage("Autosaving...");
                DocumentSetSaver.save(recovery.toString(), ds);
                editor.get().nonmodalMessage("Autosaved as " + recovery);
            }
            catch (IOException | IllegalArgumentException | SecurityException e)
            {
                ui
                        .showModalMessage("Autosave failed",
                                "The document could not be autosaved: " + e.getMessage(),
                                () -> AbstractEditorAction.redrawNow(eventBus));
            }

            /* Paint the result immediately because the editor is still waiting for input. */
            AbstractEditorAction.redrawNow(eventBus);
        });
    }

    /* Use the configured autosave directory or the directory containing the named set. */
    private static Path recoveryPath(Path original, @Nullable String autosaves, String pattern)
    {
        String leaf = original
                .getFileName()
                .toString();
        if (leaf.endsWith(".wg"))
            leaf = leaf.substring(0, leaf.length() - 3);
        Path directory = autosaves == null ? original.getParent() : Path
                .of(autosaves)
                .toAbsolutePath();

        /* Expand fields in one pass so percent signs in the source filename stay literal. */
        StringBuilder filename = new StringBuilder();
        Matcher fields = FIELDS.matcher(pattern);
        int end = 0;
        String time = LocalDateTime
                .now()
                .format(TIMESTAMP);
        while (fields.find())
        {
            filename.append(pattern, end, fields.start());
            filename.append(switch (fields
                    .group(1)
                    .charAt(0))
            {
                case 'f', 'F' -> leaf;
                case 't', 'T' -> time;
                default -> "%";
            });
            end = fields.end();
        }
        filename.append(pattern, end, pattern.length());
        return directory.resolve(filename.toString());
    }

    /* Report the changed autosave schedule after configuring or loading a set. */
    private static void announce(WordProcessor wordProcessor, AutosaveDocumentSetSettings settings)
    {
        if (settings.enabled)
            wordProcessor.nonmodalMessage("Autosave is enabled. Next save in " + settings.period + (settings.period == 1 ? " minute." : " minutes."));
        else
            wordProcessor.nonmodalMessage("Autosave is disabled.");
    }

    /* Configuration user interface. */
    public static final class ConfigureAutosaveAction extends AbstractEditorAction implements VoidAction
    {
        private final Ui ui;
        private final GlobalSettings globalSettings;

        @Inject
        public ConfigureAutosaveAction(WordProcessor wordProcessor, EventBus eventBus, Ui ui, GlobalSettings globalSettings)
        {
            super(wordProcessor, eventBus);
            this.ui = ui;
            this.globalSettings = globalSettings;
        }

        /* Treat non-integers and values outside the supported range as invalid periods. */
        private static int parsePeriod(String text)
        {
            try
            {
                return Integer.parseInt(text.strip());
            }
            catch (NumberFormatException e)
            {
                return 0;
            }
        }

        private static LabelWidget label(int row, String text)
        {
            return new LabelWidget()
                    .setBounds(1, row, 32, row)
                    .setAlign(LabelWidget.Alignment.LEFT)
                    .setValue(text);
        }

        @Override
        public void execute() throws FailedActionException
        {
            /* Autosave needs the manually saved filename to derive its recovery path. */
            DocumentSet ds = getDocumentSet();
            if (ds.name == null)
            {
                ui.showModalMessage("Autosave not available",
                        "You cannot use autosave until you have manually saved your document at least once, " + "so that Autosave knows what base filename to use.",
                        this::redrawNow);
                queueAsyncRedraw();
                throw new FailedActionException();
            }

            /* Update the example whenever the pattern field is drawn. */
            class FilenamePatternField extends TextFieldWidget
            {
                private final LabelWidget preview;

                FilenamePatternField(LabelWidget preview)
                {
                    this.preview = preview;
                }

                @Override
                public void draw()
                {
                    super.draw();
                    try
                    {
                        String filename = recoveryPath(Path
                                .of(ds.name)
                                .toAbsolutePath(), globalSettings.directories.autosaves, value).toString();
                        /* Keep the filename end visible when the directory path is long. */
                        Screen screen = getScreen();
                        int width = screen.getStringWidth(filename);
                        if (width > preview.realwidth)
                        {
                            String ellipsis = ".".repeat(min(3, preview.realwidth));
                            int available = preview.realwidth - ellipsis.length();
                            int start = 0;
                            while (width > available && start < filename.length())
                            {
                                int next = filename.offsetByCodePoints(start, 1);
                                width -= screen.getStringWidth(filename.substring(start, next));
                                start = next;
                            }
                            filename = ellipsis + filename.substring(start);
                        }
                        preview.setValue(filename);
                    }
                    catch (IllegalArgumentException e)
                    {
                        preview.setValue("");
                    }
                    preview.draw();
                }
            }

            /* Keep the pending edits in the widgets until the user confirms valid settings. */
            AutosaveDocumentSetSettings settings = ds.addOns.autosave;
            CheckboxWidget enabled;
            TextFieldWidget period;
            TextFieldWidget pattern;
            LabelWidget preview;
            Form form = ui
                    .newForm()
                    .setTitle("Configure Autosave")
                    .setHeight(9)
                    .setRedraw(this::redrawNow)
                    .setHelpText("SPACE to toggle, RETURN to confirm, ESCAPE to cancel")
                    .on("KEY_RETURN", Widget.Action.CONFIRM)
                    .on("KEY_ENTER", Widget.Action.CONFIRM)
                    .add(enabled = new CheckboxWidget()
                            .setBounds(1, 1, -1, 1)
                            .setLabel("Enable autosaving")
                            .setValue(settings.enabled))
                    .add(label(3, "Period between saves (minutes):"))
                    .add(period = new TextFieldWidget()
                            .setBounds(33, 3, -1, 3)
                            .setValue(Integer.toString(settings.period)))
                    .add(label(5, "Autosave filename pattern:"))
                    .add(preview = new LabelWidget().setBounds(1, 7, -1, 7))
                    .add(pattern = new FilenamePatternField(preview)
                            .setBounds(33, 5, -1, 5)
                            .setValue(settings.pattern));

            /* Validate the interval and filename substitutions before saving the settings. */
            while (form.run())
            {
                int minutes = parsePeriod(period.value);
                String error = minutes <= 0 ? "The period must be a positive whole number." : pattern.value.isEmpty() ? "The filename pattern cannot be empty." : !VALID_PATTERN
                        .matcher(pattern.value)
                        .matches() ? "The filename pattern can only contain %%, %F or %T fields." : null;
                if (error != null)
                {
                    ui.showModalMessage("Parameter error", error, this::redrawNow);
                    continue;
                }
                settings.enabled = enabled.value;
                settings.period = minutes;
                settings.pattern = pattern.value;
                settings.lastsaved = null;
                ds.touch();
                announce(wordProcessor, settings);
                return;
            }
            queueAsyncRedraw();
            throw new FailedActionException();
        }
    }
}
