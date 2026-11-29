package com.cowlark.wordgrinder.app;

import com.cowlark.wordgrinder.addons.lookandfeel.LookAndFeelAddon;
import com.cowlark.wordgrinder.addons.statusbar_charstyle.StatusbarCharStyleAddon;
import com.cowlark.wordgrinder.addons.undo.CheckpointAction;
import com.cowlark.wordgrinder.app.Navigation.*;
import com.cowlark.wordgrinder.document.Document;
import com.cowlark.wordgrinder.document.DocumentSet;
import com.cowlark.wordgrinder.document.DocumentStyle;
import com.cowlark.wordgrinder.document.GlobalSettings;
import com.cowlark.wordgrinder.document.Paragraph;
import com.cowlark.wordgrinder.document.Position;
import com.cowlark.wordgrinder.app.RedrawScreenAction.LinePosition;
import com.cowlark.wordgrinder.eventbus.ChangedEvent;
import com.cowlark.wordgrinder.eventbus.DocumentLoadedEvent;
import com.cowlark.wordgrinder.eventbus.EventBus;
import com.cowlark.wordgrinder.eventbus.IdleEvent;
import com.cowlark.wordgrinder.eventbus.KeyTypedEvent;
import com.cowlark.wordgrinder.eventbus.MovedEvent;
import com.cowlark.wordgrinder.eventbus.RedrawEvent;
import com.cowlark.wordgrinder.eventbus.RegisterAddonsEvent;
import com.cowlark.wordgrinder.eventbus.WaitingForUserEvent;
import com.cowlark.wordgrinder.nativeinterface.Screen;
import com.cowlark.wordgrinder.nativeinterface.Screen.InputEvent;
import com.cowlark.wordgrinder.nativeinterface.Screen.KeyInputEvent;
import com.cowlark.wordgrinder.nativeinterface.Screen.MouseInputEvent;
import com.cowlark.wordgrinder.nativeinterface.System;
import com.cowlark.wordgrinder.ui.*;
import com.cowlark.wordgrinder.utils.Injector.Inject;
import com.google.common.collect.ImmutableMap;
import org.jspecify.annotations.Nullable;

import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static com.cowlark.wordgrinder.ui.Action.ActionResult.FAILED;
import static com.cowlark.wordgrinder.ui.Action.ActionResult.SUCCEEDED;
import static java.lang.Math.max;
import static java.lang.Math.min;

/**
 * The word-processor input loop, translated from main.lua.
 */
public class WordProcessor
{
    private final Ui ui;
    private final Screen screen;
    private final Navigation navigation;
    private final GlobalSettings globalSettings;

    /* Own the active document set and its per-set preferences. */
    private DocumentSet documentSet;
    private ImmutableMap<String, DocumentStyle> documentStyles = ImmutableMap.of();

    /* Notify listeners only when the cursor or active document changes. */
    private final StatusbarCharStyleAddon charStyleAddon;
    private Document lastCursorDocument;
    private Position lastCursorPosition = new Position(0, 0, 0);

    /* Retain the document positions from the latest redraw. */
    private @Nullable LinePosition[] lineIndex = new LinePosition[0];

    /* Dispatch editor events and determine when the input loop is idle. */
    private final EventBus eventBus;
    private static final double IDLE_TIME = (Ui.BLINK_ON_TIME + Ui.BLINK_OFF_TIME) * 5;

    private final List<String> messages = new ArrayList<>();

    /* Mouse selection tracks the initial press across subsequent drag and release events. */
    private boolean oldMouseButton;
    private int oldMouseX;
    private int oldMouseY;

    /* Receive the editor services and create the initial document set. */
    @Inject
    public WordProcessor(Ui ui, Screen screen, EventBus eventBus, Navigation navigation, GlobalSettings globalSettings)
    {
        this.ui = ui;
        this.screen = screen;
        this.eventBus = eventBus;
        this.navigation = navigation;
        this.globalSettings = globalSettings;

        /* Create the initial document with the editor's rendering collaborators. */
        this.documentSet = new DocumentSet();
        updateDocumentStyles();

        /* Attach the character style add-on to this editor's events. */
        lastCursorDocument = documentSet.current;
        charStyleAddon = new StatusbarCharStyleAddon(eventBus, this::getCurrentDocument);
    }

    /**
     * Returns the document set owned by this editor.
     */
    public DocumentSet getDocumentSet()
    {
        return documentSet;
    }

    /**
     * Returns the current selection in the document set.
     */
    public Document getCurrentDocument()
    {
        return getDocumentSet().current;
    }

    /** Installs a prepared document set and refreshes its editor state. */
    public void changeDocumentSet(DocumentSet set)
    {
        /* Install the set before notifying listeners so they see its selected document. */
        documentSet = set;
        set.documentIndex.clear();
        for (Document document : set.documents)
            set.documentIndex.put(document.name, document);
        lineIndex = new LinePosition[0];

        /* Register add-ons against the new set and prepare the current document for display. */
        LookAndFeelAddon.applyTheme(ui, globalSettings.lookandfeel);
        eventBus.fireEvent(new RegisterAddonsEvent());
        updateDocumentStyles();
        getCurrentDocument().renumber();
        resize(screen.getScreenSize()[0], globalSettings);

        /* Reset the old typing override and let the normal redraw path track the new cursor. */
        charStyleAddon.setCurrentStyleHint(0, 0);
        eventBus.fireEvent(new DocumentLoadedEvent());
        queueRedraw();
    }

    /**
     * Returns the document styles by name in their display order.
     */
    public Map<String, DocumentStyle> getDocumentStyles()
    {
        return documentStyles;
    }

    /**
     * Rebuilds the style registry using the current look-and-feel settings.
     */
    public final void updateDocumentStyles()
    {
        /* Dense paragraphs trade blank lines for a first-line indent. */
        boolean dense = globalSettings.lookandfeel.denseparagraphs;
        int spacing = dense ? 0 : 1;
        var plainText = DocumentStyle.builder("Plain text", "P")
                .setAbove(spacing)
                .setBelow(spacing)
                .setFirstIndent(dense ? 4 : 0)
                .build();

        /* Keep the order and names used by the Lua paragraph styles menu. */
        var styles = ImmutableMap.<String, DocumentStyle>builder();
        for (DocumentStyle style : List.of(plainText,
                DocumentStyle.builder("Heading #1", "H1").setAbove(3).setBelow(1).setNextStyle("P").build(),
                DocumentStyle.builder("Heading #2", "H2").setAbove(2).setBelow(1).setNextStyle("P").build(),
                DocumentStyle.builder("Heading #3", "H3").setAbove(1).setBelow(1).setNextStyle("P").build(),
                DocumentStyle.builder("Heading #4", "H4").setAbove(1).setBelow(1).setNextStyle("P").build(),
                DocumentStyle.builder("Indented text", "Q").setAbove(1).setBelow(1).setIndent(4).build(),
                DocumentStyle.builder("List item with bullet", "LB")
                        .setAbove(1)
                        .setBelow(1)
                        .setIndent(4)
                        .setBullet("-")
                        .setList(true)
                        .build(),
                DocumentStyle.builder("List item with number", "LN")
                        .setAbove(1)
                        .setBelow(1)
                        .setIndent(4)
                        .setNumbered(true)
                        .setList(true)
                        .build(),
                DocumentStyle.builder("List item without bullet", "L")
                        .setAbove(1)
                        .setBelow(1)
                        .setIndent(4)
                        .setList(true)
                        .build(),
                DocumentStyle.builder("Indented text, run together", "V").setIndent(4).build(),
                DocumentStyle.builder("Preformatted text", "PRE").setIndent(4).build(),
                DocumentStyle.builder("Raw data exported to output file", "RAW").build()))
            styles.put(style.name(), style);
        documentStyles = styles.buildOrThrow();

        /* Apply changed styles to existing paragraphs so their layout uses the new settings. */
        for (Document document : documentSet.documents)
            refreshParagraphStyles(document);
        if (documentSet.clipboard != null)
            refreshParagraphStyles(documentSet.clipboard);
    }

    private void refreshParagraphStyles(Document document)
    {
        /* Copy the paragraph list only if any style has actually changed. */
        List<Paragraph> original = document.paragraphs;
        List<Paragraph> replacement = original;
        for (int index = 0; index < original.size(); index++)
        {
            Paragraph paragraph = original.get(index);
            DocumentStyle style = documentStyles.get(paragraph.style().name());
            if (style != null && !style.equals(paragraph.style()))
            {
                if (replacement == original)
                    replacement = new ArrayList<>(original);
                replacement.set(index, paragraph.withStyle(style));
            }
        }
        document.paragraphs = replacement;
    }

    /**
     * Adds a transient message and schedules its display.
     */
    public void nonmodalMessage(String text)
    {
        messages.add(text);
        queueRedraw();
    }

    /* Schedule a repaint on the next pass through the input loop. */
    void queueRedraw()
    {
        var document = getCurrentDocument();
        var position = new Position(document.cursorParagraph, document.cursorWord, document.cursorOffset);
        if (document != lastCursorDocument || !position.equals(lastCursorPosition))
        {
            lastCursorDocument = document;
            lastCursorPosition = position;
            eventBus.fireEvent(new MovedEvent());
        }
        eventBus.fireAsyncEvent(RedrawEvent.INSTANCE);
    }

    /* Allow editing commands to read or override the current typing style. */
    StatusbarCharStyleAddon charStyle()
    {
        return charStyleAddon;
    }

    /**
     * Clears messages after input other than a resize event, matching Lua.
     */
    public void resetNonmodalMessages()
    {
        messages.clear();
    }

    /* Share the editor's display and pending messages with the redraw action. */
    Ui ui()
    {
        return ui;
    }

    Screen screen()
    {
        return screen;
    }

    List<String> messages()
    {
        return messages;
    }

    EventBus eventBus()
    {
        return eventBus;
    }

    /* Publish the document positions from the latest redraw. */
    void setLineIndex(@Nullable LinePosition[] lineIndex)
    {
        this.lineIndex = lineIndex;
    }

    /* Look up the closest document row at or above the supplied screen row. */
    @Nullable LinePosition getPositionOfLine(int y)
    {
        for (int row = min(y, lineIndex.length - 1); row >= 0; row--)
            if (lineIndex[row] != null)
                return lineIndex[row];
        return null;
    }

    /* Centre the paper and reserve two extra columns for a visible margin. */
    int resize(int width, GlobalSettings globalSettings)
    {
        var settings = globalSettings.lookandfeel;
        int maximumWidth = settings.enabled ? min(width, settings.maxwidth) : width;
        var document = getCurrentDocument();
        int centredMargin = (width - maximumWidth) / 2;
        int paperMargin = document.margin > 0 ? max(document.margin + 2, centredMargin) : centredMargin;
        document.wrap(width - 2 * paperMargin, settings.fullstopspaces);
        return paperMargin;
    }

    /* Resize the paper and set the current document's wrap width. */
    public static class ResizeScreenAction implements VoidAction
    {
        /* Read the editor viewport and the user's look-and-feel settings. */
        private final WordProcessor wordProcessor;
        private final GlobalSettings globalSettings;

        @Inject
        public ResizeScreenAction(WordProcessor wordProcessor, GlobalSettings globalSettings)
        {
            this.wordProcessor = wordProcessor;
            this.globalSettings = globalSettings;
        }

        @Override
        public ActionResult execute()
        {
            /* Refresh the screen dimensions before calculating the paper margin. */
            int[] size = wordProcessor.screen.getScreenSize();
            wordProcessor.resize(size[0], globalSettings);
            return SUCCEEDED;
        }
    }

    /* Configure the global appearance and refresh the active document. */
    public static class ConfigureLookAndFeelAction implements VoidAction
    {
        private final WordProcessor wordProcessor;
        private final LookAndFeelAddon addon;
        private final System system;

        @Inject
        public ConfigureLookAndFeelAction(WordProcessor wordProcessor, LookAndFeelAddon addon, System system)
        {
            this.wordProcessor = wordProcessor;
            this.addon = addon;
            this.system = system;
        }

        @Override
        public ActionResult execute()
        {
            /* Use the normal editor redraw and error dialogues behind the configuration form. */
            GlobalSettings settings = wordProcessor.globalSettings;
            if (!addon.configure(settings.lookandfeel, () -> Action.of(RedrawScreenAction.class).execute(),
                    wordProcessor::modalMessage))
                return FAILED;

            /* Apply the theme and recompute wrapping and paragraph styles immediately. */
            LookAndFeelAddon.applyTheme(wordProcessor.ui, settings.lookandfeel);
            wordProcessor.updateDocumentStyles();
            wordProcessor.resize(wordProcessor.screen.getScreenSize()[0], settings);
            wordProcessor.queueRedraw();

            /* Report persistence errors without losing the user's session preferences. */
            try
            {
                settings.saveGlobalSettings(system.getConfigDirectory());
            }
            catch (IOException | IllegalArgumentException e)
            {
                wordProcessor.modalMessage("Settings could not be saved", e.getMessage());
                return FAILED;
            }
            return SUCCEEDED;
        }
    }

    public static class TerminateProgramAction implements VoidAction
    {
        /* Use the runtime backend to terminate the process. */
        private final System system;

        @Inject
        public TerminateProgramAction(System system)
        {
            this.system = system;
        }

        @Override
        public ActionResult execute()
        {
            system.exit(0);
            return SUCCEEDED;
        }
    }

    /* Master bindings take precedence over printable input and menu accelerators. */
    private void handleKeyEvent(String key, Map<String, VoidAction> masterKeymap)
    {
        VoidAction action = masterKeymap.get(key);
        if (action != null)
            action.execute();
        else if (!key.startsWith("KEY_"))
        {
            Action.of(CheckpointAction.class).execute();
            Action.of(TypeWhileSelectedAction.class).execute();
            KeyTypedEvent payload = new KeyTypedEvent(key);
            eventBus.fireEvent(payload);
            Action.of(InsertStringIntoWordAction.class).execute(payload.value);
        }
        else if (!Action.of(ActivateMenuAction.class).executeAccelerator(key))
        {
            nonmodalMessage(key.substring(4) + " is not bound --- try ESCAPE for a menu");
        }
    }

    /* Preserve click-versus-drag state while document selection commands remain unported. */
    private void handleMouseEvent(MouseInputEvent mouse)
    {
        if (mouse.b())
        {
            if (!oldMouseButton)
            {
                oldMouseX = mouse.x();
                oldMouseY = mouse.y();
                Action.of(UnsetMarkAction.class).execute();
                Action.of(GotoXYPositionAction.class).execute(mouse.x(), mouse.y());
                Action.of(SetMarkAction.class).execute();
            }
            else
            {
                Action.of(GotoXYPositionAction.class).execute(mouse.x(), mouse.y());
            }
        }
        if (!mouse.b() && oldMouseButton && mouse.x() == oldMouseX && mouse.y() == oldMouseY)
        {
            Action.of(UnsetMarkAction.class).execute();
        }
        oldMouseButton = mouse.b();
    }

    /* Flush deferred events before waiting, and keep servicing idle timeouts until input arrives. */
    private void eventLoop(Map<String, VoidAction> masterKeymap)
    {
        while (true)
        {
            /* Document-set change tracking is deferred until DocumentSet is ported. */
            eventBus.flushAsyncEvents();
            eventBus.fireEvent(new WaitingForUserEvent());
            InputEvent input;
            do
            {
                input = ui.getCharWithBlinkingCursor(IDLE_TIME);
                if (input.isKey("KEY_TIMEOUT"))
                    eventBus.fireEvent(new IdleEvent());
            } while (input.isKey("KEY_TIMEOUT"));

            /* Resizes retain transient messages; all other input dismisses them. */
            if (!input.isKey("KEY_RESIZE"))
                resetNonmodalMessages();
            if (input instanceof MouseInputEvent mouse)
                handleMouseEvent(mouse);
            else if (input instanceof KeyInputEvent key)
                handleKeyEvent(key.key(), masterKeymap);

            /* Match Lua's cancellation before attempting the eventual quit command. */
            if (ui.isQuitting())
            {
                ui.cancelQuit();
                Action.of(TerminateProgramAction.class).execute();
            }
        }
    }

    /* Use the existing form widgets for the recoverable internal-error dialogue. */
    protected void modalMessage(String title, String text)
    {
        ui.newForm()
                .setTitle(title)
                .setHeight(2)
                .setStretchy(true)
                .setRedraw(() -> Action.of(RedrawScreenAction.class).execute())
                .setHelpText("press SPACE to continue")
                .on(" ", Widget.Action.CONFIRM)
                .add(new WrappedLabelWidget().setBounds(1, 1, -1, -3).setValue(text))
                .run();
        eventBus.fireEvent(RedrawEvent.INSTANCE);
    }

    /**
     * Runs the main input loop on an already initialised screen, recovering from exceptions.
     */
    public void run()
    {
        /* Update word counts and numbered paragraph styles when the document changes. */
        eventBus.addEventListener(ChangedEvent.class, e -> getCurrentDocument().renumber());
        eventBus.addEventListener(RedrawEvent.class, e -> Action.of(RedrawScreenAction.class).execute());

        /* Prepare the initial document set once the screen is active. */
        changeDocumentSet(getDocumentSet());

        /* Resolve master bindings through the injector when their keys are pressed. */
        ImmutableMap<String, VoidAction> masterKeymap = ImmutableMap.<String, VoidAction>builder()
                .put("KEY_RESIZE", Action.of(ResizeScreenAction.class, RedrawScreenAction.class))
                .put("KEY_REDRAW", Action.of(RedrawScreenAction.class))
                .put(" ",
                        Action.of(CheckpointAction.class, TypeWhileSelectedAction.class, SplitCurrentWordAction.class))
                .put("KEY_RETURN",
                        Action.of(CheckpointAction.class, TypeWhileSelectedAction.class, SplitCurrentParagraphAction.class))
                .put("KEY_ESCAPE", Action.of(ActivateMenuAction.class))
                .put("KEY_MENU", Action.of(ActivateMenuAction.class))
                .put("KEY_QUIT", Action.of(TerminateProgramAction.class))
                .build();

        /* Keep the welcome message and restart after reporting an internal error. */
        nonmodalMessage("Welcome to WordGrinder! Press ESC to show the menu.");
        for (; ; )
        {
            try
            {
                eventLoop(masterKeymap);
            }
            catch (Exception e)
            {
                StringWriter traceback = new StringWriter();
                e.printStackTrace(new PrintWriter(traceback));
                java.lang.System.out.print(traceback);
                modalMessage("Internal error!",
                        "Something went wrong inside WordGrinder! I'll try and " + "continue but you should save your work immediately (under a " + "different filename), exit, and send the following technical " + "information to the author:\n\n" + traceback);
            }
        }
    }
}
