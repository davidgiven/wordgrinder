/* © 2008 David Given.
 * WordGrinder is licensed under the MIT open source licence. See the COPYING
 * file in this distribution for the full text.
 */
package com.cowlark.wordgrinder.app;

import com.cowlark.wordgrinder.BuildInfo;
import com.cowlark.wordgrinder.document.Document;
import com.cowlark.wordgrinder.document.DocumentSet;
import com.cowlark.wordgrinder.eventbus.EventBus;
import com.cowlark.wordgrinder.nativeinterface.Screen;
import com.cowlark.wordgrinder.ui.Action;
import com.cowlark.wordgrinder.ui.Command;
import com.cowlark.wordgrinder.ui.FailedActionException;
import com.cowlark.wordgrinder.ui.LabelWidget;
import com.cowlark.wordgrinder.ui.Menu;
import com.cowlark.wordgrinder.ui.MenuTree;
import com.cowlark.wordgrinder.ui.Ui;
import com.cowlark.wordgrinder.ui.VoidAction;
import com.cowlark.wordgrinder.ui.Widget;
import com.cowlark.wordgrinder.utils.Injector.Inject;

/**
 * Commands for application controls, and selection.
 */
public final class ApplicationActions
{
    /* Open the top-level menu from a key binding or activate a supplied menu. */
    public static class ActivateMenuAction extends AbstractEditorAction implements VoidAction
    {
        /* Keep the lazily constructed menus with this editor action. */
        private final MenuDefinitions menus;
        private final MenuTree menuTree;

        @Inject
        public ActivateMenuAction(WordProcessor wordProcessor, EventBus eventBus, MenuTree menuTree, MenuDefinitions menus)
        {
            super(wordProcessor, eventBus);
            this.menuTree = menuTree;
            this.menus = menus;
        }

        @Override
        @Command
        public void execute()
        {
            execute(menus.getTopLevel(wordProcessor));
        }

        /* Run an editor accelerator against the same menu tree and settings as activation. */
        public boolean executeAccelerator(String key) throws FailedActionException
        {
            VoidAction action = menuTree.lookupAccelerator(menus.getTopLevel(wordProcessor), getDocumentSet().menu,
                    key, this::redrawNow, wordProcessor::nonmodalMessage);
            if (action == null)
                return false;

            action.execute();
            return true;
        }

        @Command
        public void execute(Menu menu)
        {
            menuTree.activate(menu, getDocumentSet().menu,
                    this::redrawNow,
                    wordProcessor::nonmodalMessage);
        }
    }

    /* Represent Cmd.ToggleMark from navigate.lua. */
    public static class ToggleMarkAction extends AbstractEditorAction implements VoidAction
    {
        /* Pass the injected processor to the shared editor action. */
        @Inject
        public ToggleMarkAction(WordProcessor wordProcessor, EventBus eventBus)
        {
            super(wordProcessor, eventBus);
        }

        @Override
        @Command
        public void execute()
        {
            Document document = getCurrentDocument();
            if (document.markParagraph != -1)
            {
                unsetMark(document);
                document.stickySelection = false;
            }
            else
            {
                setMark(document, true);
                queueAsyncRedraw();
            }
        }
    }

    /* Represent Cmd.SetMark from navigate.lua. */
    public static class SetMarkAction extends AbstractEditorAction implements VoidAction
    {
        /* Pass the injected processor to the shared editor action. */
        @Inject
        public SetMarkAction(WordProcessor wordProcessor, EventBus eventBus)
        {
            super(wordProcessor, eventBus);
        }

        @Override
        @Command
        public void execute()
        {
            Document document = getCurrentDocument();
            if (document.markParagraph == -1)
                setMark(document, false);
        }
    }

    /* Represent Cmd.UnsetMark from navigate.lua. */
    public static class UnsetMarkAction extends AbstractEditorAction implements VoidAction
    {
        /* Pass the injected processor to the shared editor action. */
        @Inject
        public UnsetMarkAction(WordProcessor wordProcessor, EventBus eventBus)
        {
            super(wordProcessor, eventBus);
        }

        @Override
        @Command
        public void execute()
        {
            Document document = getCurrentDocument();
            unsetMark(document);
        }
    }

    /* Represent Cmd.MoveWhileSelected from navigate.lua. */
    public static class MoveWhileSelectedAction extends AbstractEditorAction implements VoidAction
    {
        /* Pass the injected processor to the shared editor action. */
        @Inject
        public MoveWhileSelectedAction(WordProcessor wordProcessor, EventBus eventBus)
        {
            super(wordProcessor, eventBus);
        }

        @Override
        @Command
        public void execute()
        {
            Document document = getCurrentDocument();
            if (document.markParagraph != -1 && !document.stickySelection)
                unsetMark(document);
        }
    }

    /* Represent Cmd.SelectWord from navigate.lua. */
    public static class SelectWordAction extends AbstractEditorAction implements VoidAction
    {
        /* Pass the injected processor to the shared editor action. */
        @Inject
        public SelectWordAction(WordProcessor wordProcessor, EventBus eventBus)
        {
            super(wordProcessor, eventBus);
        }

        @Override
        @Command
        public void execute()
        {
            Document document = getCurrentDocument();
            unsetMark(document);
            document.cursorOffset = 0;
            setMark(document, false);
            document.cursorOffset = word(document).length();
            queueAsyncRedraw();
        }
    }

    /* Represent Cmd.SetViewMode from margin.lua. */
    public static class SetViewModeAction extends AbstractEditorAction
    {
        @Inject
        public SetViewModeAction(WordProcessor wordProcessor, EventBus eventBus)
        {
            super(wordProcessor, eventBus);
        }

        @Command
        public void execute(Document.ViewMode mode)
        {
            /* Describe the selected margin display. */
            String message = switch (mode)
            {
                case HIDDEN -> "Hiding margin.";
                case PARAGRAPH_STYLES -> "Margin now displays paragraph styles.";
                case PARAGRAPH_NUMBERS -> "Margin now displays paragraph numbers.";
                case WORD_COUNTS -> "Margin now displays word counts.";
            };

            /* Touch the document set, resize the paper and queue a redraw. */
            getCurrentDocument().viewMode = mode;
            getDocumentSet().touch();
            Action
                    .of(ResizeScreenAction.class)
                    .execute();
            wordProcessor.nonmodalMessage(message);
        }
    }

    /* Represent Cmd.ToggleStatusBar from navigate.lua. */
    public static class ToggleStatusBarAction extends AbstractEditorAction implements VoidAction
    {
        /* Pass the injected processor to the shared editor action. */
        @Inject
        public ToggleStatusBarAction(WordProcessor wordProcessor, EventBus eventBus)
        {
            super(wordProcessor, eventBus);
        }

        @Override
        @Command
        public void execute()
        {
            DocumentSet ds = getDocumentSet();
            ds.statusBar = !ds.statusBar;
            wordProcessor.nonmodalMessage(ds.statusBar ? "Status bar enabled." : "Status bar disabled.");
        }
    }

    /* Represent Cmd.AboutWordGrinder from navigate.lua. */
    public static class AboutWordGrinderAction implements VoidAction
    {
        /* Use the display services and event bus for the dialogue. */
        private final Screen screen;
        private final Ui ui;
        private final EventBus eventBus;

        @Inject
        public AboutWordGrinderAction(Screen screen, Ui ui, EventBus eventBus)
        {
            this.screen = screen;
            this.ui = ui;
            this.eventBus = eventBus;
        }

        /* Centre each label across the interior of the form. */
        private static LabelWidget label(int row, String text)
        {
            return new LabelWidget()
                    .setBounds(1, row, -1, row)
                    .setValue(text);
        }

        @Override
        @Command
        public void execute()
        {
            /* Lay out the Lua About dialogue using the default large form width. */
            String copyright = screen.useUnicode() ? "©" : "(c)";
            ui
                    .newForm()
                    .setTitle("About WordGrinder")
                    .setHeight(12)
                    .setHelpText("press SPACE to continue")
                    .setRedraw(() -> AbstractEditorAction.redrawNow(eventBus))
                    .onEnter(Widget.Action.CONFIRM)
                    .on(" ", Widget.Action.CONFIRM)
                    .add(label(1, "WordGrinder " + BuildInfo.VERSION))
                    .add(label(2, copyright + " 2007-2022 David Given"))
                    .add(label(4, "File format version " + BuildInfo.FILE_FORMAT))
                    .add(label(6, "Cat vacuuming (n): pointless or otherwise inefficient"))
                    .add(label(7, "    displacement activity to avoid having to settle  "))
                    .add(label(8, "    down and do some real writing.                   "))
                    .add(label(10, "For more information, see http://cowlark.com/wordgrinder."))
                    .run();
            AbstractEditorAction.queueAsyncRedraw(eventBus);
        }
    }
}
