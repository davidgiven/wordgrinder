package com.cowlark.wordgrinder.app;

import com.cowlark.wordgrinder.app.ApplicationActions.ActivateMenuAction;
import com.cowlark.wordgrinder.app.ApplicationActions.SetMarkAction;
import com.cowlark.wordgrinder.app.ApplicationActions.UnsetMarkAction;
import com.cowlark.wordgrinder.app.FileIO.LoadDocumentSetAction;
import com.cowlark.wordgrinder.app.NavigationActions.GotoXYPositionAction;
import com.cowlark.wordgrinder.app.RedrawScreenAction.LinePosition;
import com.cowlark.wordgrinder.app.TypingActions.InsertStringIntoWordAction;
import com.cowlark.wordgrinder.app.TypingActions.SplitCurrentParagraphAction;
import com.cowlark.wordgrinder.app.TypingActions.SplitCurrentWordAction;
import com.cowlark.wordgrinder.app.TypingActions.TypeWhileSelectedAction;
import com.cowlark.wordgrinder.app.autosave.AutosaveAddon;
import com.cowlark.wordgrinder.app.debug.DebugAddon;
import com.cowlark.wordgrinder.app.lookandfeel.LookAndFeelAddon;
import com.cowlark.wordgrinder.app.lookandfeel.LookAndFeelGlobalSettings;
import com.cowlark.wordgrinder.app.recents.RecentsAddon;
import com.cowlark.wordgrinder.app.smartquotes.SmartQuotesAddon;
import com.cowlark.wordgrinder.app.spillchocker.SpellcheckerAddon;
import com.cowlark.wordgrinder.app.statusbar_charstyle.StatusbarCharStyleAddon;
import com.cowlark.wordgrinder.app.statusbar_pagecount.StatusbarPageCountAddon;
import com.cowlark.wordgrinder.app.statusbar_position.StatusbarPositionAddon;
import com.cowlark.wordgrinder.app.statusbar_wordcount.StatusbarWordCountAddon;
import com.cowlark.wordgrinder.app.undo.UndoAddon.CheckpointAction;
import com.cowlark.wordgrinder.document.Document;
import com.cowlark.wordgrinder.document.DocumentSet;
import com.cowlark.wordgrinder.document.DocumentStyle;
import com.cowlark.wordgrinder.document.DocumentStylesSupplier;
import com.cowlark.wordgrinder.document.GlobalSettings;
import com.cowlark.wordgrinder.document.Position;
import com.cowlark.wordgrinder.eventbus.ChangedEvent;
import com.cowlark.wordgrinder.eventbus.DocumentLoadedEvent;
import com.cowlark.wordgrinder.eventbus.DocumentModifiedEvent;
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
import com.cowlark.wordgrinder.ui.Action;
import com.cowlark.wordgrinder.ui.FailedActionException;
import com.cowlark.wordgrinder.ui.Ui;
import com.cowlark.wordgrinder.ui.VoidAction;
import com.cowlark.wordgrinder.utils.Injector;
import com.cowlark.wordgrinder.utils.Injector.Inject;
import com.google.common.collect.ImmutableMap;
import org.jspecify.annotations.Nullable;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static java.lang.Math.max;
import static java.lang.Math.min;

/**
 * The word-processor input loop, translated from main.lua.
 */
public class WordProcessor
{
    private static final double IDLE_TIME = (Ui.BLINK_ON_TIME + Ui.BLINK_OFF_TIME) * 5;
    private final Ui ui;
    private final Screen screen;
    private final NavigationActions navigation;
    private final GlobalSettings globalSettings;
    /* Notify listeners only when the cursor or active document changes. */
    private final StatusbarCharStyleAddon charStyleAddon;
    /* Dispatch editor events and determine when the input loop is idle. */
    private final EventBus eventBus;
    private final List<String> messages = new ArrayList<>();
    /* Own the active document set and its per-set preferences. */
    private DocumentSet documentSet;
    private ImmutableMap<String, DocumentStyle> documentStyles = ImmutableMap.of();
    private Document lastCursorDocument;
    private Position lastCursorPosition = new Position(0, 0, 0);
    /* Retain the document positions from the latest redraw. */
    private @Nullable LinePosition[] lineIndex = new LinePosition[0];
    /* Mouse selection tracks the initial press across subsequent drag and release events. */
    private boolean oldMouseButton;
    private int oldMouseX;
    private int oldMouseY;

    /* Receive the editor services and create the initial document set. */
    @Inject
    public WordProcessor(Ui ui, Screen screen, EventBus eventBus, NavigationActions navigation,
            GlobalSettings globalSettings, System system)
    {
        this.ui = ui;
        this.screen = screen;
        this.eventBus = eventBus;
        this.navigation = navigation;
        this.globalSettings = globalSettings;

        /* Create the initial document with the editor's rendering collaborators. */
        this.documentSet = new DocumentSet();
        updateDocumentStyles();

        /* Supply the latest registry even after look-and-feel settings rebuild it. */
        Injector.bindInstance(DocumentStylesSupplier.class, this::getDocumentStyles);

        /* Attach the character style add-on to this editor's events. */
        lastCursorDocument = documentSet.current;
        charStyleAddon = new StatusbarCharStyleAddon(eventBus, this);
        StatusbarPageCountAddon.register(eventBus, this);
        StatusbarWordCountAddon.register(eventBus, this);
        StatusbarPositionAddon.register(eventBus, this);
        RecentsAddon.register(eventBus, this, globalSettings, system);
        DebugAddon.register(eventBus, this, globalSettings.debug);
        SmartQuotesAddon.register(eventBus, this);
        AutosaveAddon.register(eventBus, this, globalSettings);
        Injector.bindInstance(SpellcheckerAddon.class, new SpellcheckerAddon(this, globalSettings, eventBus));
        eventBus.addEventListener(RedrawEvent.class, event -> handleRedraw());
    }

    /* Build the same style registry for the editor and command-line conversion. */
    static ImmutableMap<String, DocumentStyle> createDocumentStyles(boolean dense)
    {
        /* Dense paragraphs trade blank lines for a first-line indent. */
        int spacing = dense ? 0 : 1;
        DocumentStyle plainText = DocumentStyle
                .builder("Plain text", "P")
                .setAbove(spacing)
                .setBelow(spacing)
                .setFirstIndent(dense ? 4 : 0)
                .build();

        /* Keep the order and names used by the Lua paragraph styles menu. */
        ImmutableMap.Builder<String, DocumentStyle> styles = ImmutableMap.<String, DocumentStyle>builder();
        for (DocumentStyle style : List.of(plainText,
                DocumentStyle
                        .builder("Heading #1", "H1")
                        .setAbove(3)
                        .setBelow(1)
                        .setNextStyle("P")
                        .build(),
                DocumentStyle
                        .builder("Heading #2", "H2")
                        .setAbove(2)
                        .setBelow(1)
                        .setNextStyle("P")
                        .build(),
                DocumentStyle
                        .builder("Heading #3", "H3")
                        .setAbove(1)
                        .setBelow(1)
                        .setNextStyle("P")
                        .build(),
                DocumentStyle
                        .builder("Heading #4", "H4")
                        .setAbove(1)
                        .setBelow(1)
                        .setNextStyle("P")
                        .build(),
                DocumentStyle
                        .builder("Indented text", "Q")
                        .setAbove(1)
                        .setBelow(1)
                        .setIndent(4)
                        .build(),
                DocumentStyle
                        .builder("List item with bullet", "LB")
                        .setAbove(1)
                        .setBelow(1)
                        .setIndent(4)
                        .setBullet("-")
                        .setList(true)
                        .build(),
                DocumentStyle
                        .builder("List item with number", "LN")
                        .setAbove(1)
                        .setBelow(1)
                        .setIndent(4)
                        .setNumbered(true)
                        .setList(true)
                        .build(),
                DocumentStyle
                        .builder("List item without bullet", "L")
                        .setAbove(1)
                        .setBelow(1)
                        .setIndent(4)
                        .setList(true)
                        .build(),
                DocumentStyle
                        .builder("Indented text, run together", "V")
                        .setIndent(4)
                        .build(),
                DocumentStyle
                        .builder("Preformatted text", "PRE")
                        .setIndent(4)
                        .build(),
                DocumentStyle
                        .builder("Raw data exported to output file", "RAW")
                        .build()))
            styles.put(style.name(), style);
        return styles.buildOrThrow();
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

    /* Supply the persisted paths for the recent-document submenu. */
    List<String> recentDocuments()
    {
        return globalSettings.recents;
    }

    /**
     * Installs a prepared document set and refreshes its editor state.
     */
    public void changeDocumentSet(DocumentSet ds)
    {
        /* Install the set before notifying listeners so they see its selected document. */
        documentSet = ds;
        ds.documentIndex.clear();
        for (Document document : ds.documents)
            ds.documentIndex.put(document.name, document);
        lineIndex = new LinePosition[0];

        /* Register add-ons against the new set and prepare the current document for display. */
        LookAndFeelAddon.applyTheme(ui, globalSettings.lookandfeel);
        eventBus.fireEvent(new RegisterAddonsEvent());
        updateDocumentStyles();
        getCurrentDocument().renumber(documentStyles);
        resize(screen.getScreenSize()[0], globalSettings);

        /* Reset the old typing override and let the normal redraw path track the new cursor. */
        charStyleAddon.setCurrentStyleHint(0, 0);
        eventBus.fireEvent(new DocumentLoadedEvent());
        eventBus.fireAsyncEvent(RedrawEvent.INSTANCE);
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
        documentStyles = createDocumentStyles(globalSettings.lookandfeel.denseparagraphs);
    }

    /* Apply appearance changes and refresh the active document's layout. */
    public void applyLookAndFeel()
    {
        LookAndFeelAddon.applyTheme(ui, globalSettings.lookandfeel);
        updateDocumentStyles();
        resize(screen.getScreenSize()[0], globalSettings);
        eventBus.fireAsyncEvent(RedrawEvent.INSTANCE);
    }

    /* Update the active document's derived data and display after a text edit. */
    public void textChanged()
    {
        documentSet.touch();
        getCurrentDocument().renumber(documentStyles);
        eventBus.fireEvent(new DocumentModifiedEvent());
        eventBus.fireAsyncEvent(RedrawEvent.INSTANCE);
    }

    /**
     * Adds a transient message and schedules its display.
     */
    public void nonmodalMessage(String text)
    {
        messages.add(text);
        eventBus.fireAsyncEvent(RedrawEvent.INSTANCE);
    }

    /* Notify movement before painting so the status bar uses the latest typing style. */
    private void handleRedraw()
    {
        Document document = getCurrentDocument();
        Position position = new Position(document.cursorParagraph, document.cursorWord, document.cursorOffset);
        if (document != lastCursorDocument || !position.equals(lastCursorPosition))
        {
            lastCursorDocument = document;
            lastCursorPosition = position;
            eventBus.fireEvent(new MovedEvent());
        }
        Action
                .of(RedrawScreenAction.class)
                .execute();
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
    public Ui ui()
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

    /* Find the widest style name in screen columns, as in the Lua margin controller. */
    private int styleMarginWidth()
    {
        int width = 0;
        for (DocumentStyle style : documentStyles.values())
            width = max(width, screen.getStringWidth(style.name()));
        return width;
    }

    /* Centre the paper and reserve two extra columns for a visible margin. */
    int resize(int width, GlobalSettings globalSettings)
    {
        LookAndFeelGlobalSettings settings = globalSettings.lookandfeel;
        int maximumWidth = settings.enabled ? min(width, settings.maxwidth) : width;
        Document document = getCurrentDocument();
        /* Recalculate the margin for the active document, including after edits and loads. */
        document.margin = switch (document.viewMode)
        {
            case PARAGRAPH_STYLES -> styleMarginWidth();
            case PARAGRAPH_NUMBERS -> Integer
                    .toString(document.paragraphs.size())
                    .length();
            case WORD_COUNTS -> 3;
            case HIDDEN -> 0;
        };

        /* Wrap the paper with room for the margin on each side. */
        int centredMargin = (width - maximumWidth) / 2;
        int paperMargin = document.margin > 0 ? max(document.margin + 2, centredMargin) : centredMargin;
        document.wrap(width - 2 * paperMargin, settings.fullstopspaces);
        return paperMargin;
    }

    /* Master bindings take precedence over printable input and menu accelerators. */
    private void handleKeyEvent(String key, Map<String, VoidAction> masterKeymap) throws FailedActionException
    {
        VoidAction action = masterKeymap.get(key);
        if (action != null)
            action.execute();
        else if (!key.startsWith("KEY_"))
        {
            Action
                    .of(CheckpointAction.class)
                    .execute();
            Action
                    .of(TypeWhileSelectedAction.class)
                    .execute();
            KeyTypedEvent payload = new KeyTypedEvent(key);
            eventBus.fireEvent(payload);
            Action
                    .of(InsertStringIntoWordAction.class)
                    .execute(payload.value);
        }
        else if (!Action
                .of(ActivateMenuAction.class)
                .executeAccelerator(key))
        {
            nonmodalMessage(key.substring(4) + " is not bound --- try ESCAPE for a menu");
        }
    }

    /* Preserve click-versus-drag state while document selection commands remain unported. */
    private void handleMouseEvent(MouseInputEvent mouse) throws FailedActionException
    {
        try
        {
            if (mouse.b())
            {
                if (!oldMouseButton)
                {
                    oldMouseX = mouse.x();
                    oldMouseY = mouse.y();
                    Action
                            .of(UnsetMarkAction.class)
                            .execute();
                    Action
                            .of(GotoXYPositionAction.class)
                            .execute(mouse.x(), mouse.y());
                    Action
                            .of(SetMarkAction.class)
                            .execute();
                }
                else
                {
                    Action
                            .of(GotoXYPositionAction.class)
                            .execute(mouse.x(), mouse.y());
                }
            }
            if (!mouse.b() && oldMouseButton && mouse.x() == oldMouseX && mouse.y() == oldMouseY)
            {
                Action
                        .of(UnsetMarkAction.class)
                        .execute();
            }
        }
        finally
        {
            oldMouseButton = mouse.b();
        }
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
            /* Expected command failures may report a message before the next input. */
            try
            {
                if (input instanceof MouseInputEvent mouse)
                    handleMouseEvent(mouse);
                else if (input instanceof KeyInputEvent(String key))
                    handleKeyEvent(key, masterKeymap);
            }
            catch (FailedActionException e)
            {
                if (e.getMessage() != null)
                    nonmodalMessage(e.getMessage());
            }

            /* Match Lua's cancellation before attempting the eventual quit command. */
            if (ui.isQuitting())
            {
                ui.cancelQuit();
                Action
                        .of(TerminateProgramAction.class)
                        .execute();
            }
        }
    }

    /* Use the existing form widgets for the recoverable internal-error dialogue. */
    protected void modalMessage(String title, String text)
    {
        ui.showModalMessage(title,
                text,
                () -> eventBus.fireEvent(RedrawEvent.INSTANCE));
        eventBus.fireEvent(RedrawEvent.INSTANCE);
    }

    /**
     * Runs the main input loop on an already initialised screen, recovering from exceptions.
     */
    public void run()
    {
        run(null, false);
    }

    public void run(@Nullable String filename, boolean createIfMissing)
    {
        /* Update word counts and numbered paragraph styles when the document changes. */
        eventBus.addEventListener(ChangedEvent.class, e -> getCurrentDocument().renumber(documentStyles));

        /* Prepare the initial document set once the screen is active. */
        changeDocumentSet(getDocumentSet());

        /* Prime the save name for a new positional file, or open an existing set normally. */
        if (filename != null)
        {
            if (createIfMissing && Files.notExists(Path.of(filename)))
                getDocumentSet().name = filename;
            else
            {
                try
                {
                    Action
                            .of(LoadDocumentSetAction.class)
                            .execute(filename);
                }
                catch (FailedActionException e)
                {
                    /* The load action has reported the failure; keep the initial document. */
                }
            }
        }

        /* Resolve master bindings through the injector when their keys are pressed. */
        ImmutableMap<String, VoidAction> masterKeymap = ImmutableMap
                .<String, VoidAction>builder()
                .put("KEY_RESIZE", Action.of(ResizeScreenAction.class, RedrawScreenAction.class))
                .put("KEY_REDRAW", Action.of(RedrawScreenAction.class))
                .put(" ",
                        Action.of(CheckpointAction.class, TypeWhileSelectedAction.class, SplitCurrentWordAction.class))
                .put("KEY_RETURN",
                        Action.of(CheckpointAction.class,
                                TypeWhileSelectedAction.class,
                                SplitCurrentParagraphAction.class))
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
        public void execute()
        {
            /* Refresh the screen dimensions before calculating the paper margin. */
            int[] size = wordProcessor.screen.getScreenSize();
            wordProcessor.resize(size[0], globalSettings);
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
        public void execute()
        {
            system.exit(0);
        }
    }
}
