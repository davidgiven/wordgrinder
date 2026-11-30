/* © 2008 David Given.
 * WordGrinder is licensed under the MIT open source licence. See the COPYING
 * file in this distribution for the full text.
 */
package com.cowlark.wordgrinder.app;

import com.cowlark.wordgrinder.BuildInfo;
import com.cowlark.wordgrinder.document.Document;
import com.cowlark.wordgrinder.document.DocumentSet;
import com.cowlark.wordgrinder.eventbus.ChangedEvent;
import com.cowlark.wordgrinder.eventbus.EventBus;
import com.cowlark.wordgrinder.eventbus.RedrawEvent;
import com.cowlark.wordgrinder.nativeinterface.Screen;
import com.cowlark.wordgrinder.ui.Action;
import com.cowlark.wordgrinder.ui.LabelWidget;
import com.cowlark.wordgrinder.ui.Menu;
import com.cowlark.wordgrinder.ui.MenuTree;
import com.cowlark.wordgrinder.ui.Ui;
import com.cowlark.wordgrinder.ui.VoidAction;
import com.cowlark.wordgrinder.ui.Widget;
import com.cowlark.wordgrinder.utils.Injector.Inject;

import static com.cowlark.wordgrinder.ui.Action.ActionResult.FAILED;
import static com.cowlark.wordgrinder.ui.Action.ActionResult.SUCCEEDED;

/** Commands for application controls, selection and document switching. */
public final class ApplicationActions
{
    /* Open the top-level menu from a key binding or activate a supplied menu. */
    public static class ActivateMenuAction extends EditorAction implements VoidAction
    {
        /* Keep the lazily constructed menus with this editor action. */
        private final MenuDefinitions menus = new MenuDefinitions();
        private final MenuTree menuTree;
        private final EventBus eventBus;

        @Inject
        public ActivateMenuAction(WordProcessor wordProcessor, MenuTree menuTree, EventBus eventBus)
        {
            super(wordProcessor);
            this.menuTree = menuTree;
            this.eventBus = eventBus;
        }

        @Override
        public ActionResult execute()
        {
            return execute(menus.getTopLevel(wordProcessor));
        }

        /* Run an editor accelerator against the same menu tree and settings as activation. */
        boolean executeAccelerator(String key)
        {
            VoidAction action = menuTree.lookupAccelerator(menus.getTopLevel(wordProcessor), getDocumentSet().menu,
                    key, () -> eventBus.fireEvent(RedrawEvent.INSTANCE), wordProcessor::nonmodalMessage);
            if (action == null)
                return false;

            /* Surface command feedback without opening the menu for ordinary actions. */
            ActionResult result = action.execute();
            String message = result.message();
            if (message != null)
                wordProcessor.nonmodalMessage(message);
            return true;
        }

        public ActionResult execute(Menu menu)
        {
            return menuTree.activate(menu, getDocumentSet().menu,
                    () -> eventBus.fireEvent(RedrawEvent.INSTANCE),
                    wordProcessor::nonmodalMessage);
        }
    }

    /* Represent Cmd.ToggleMark from navigate.lua. */
    public static class ToggleMarkAction extends EditorAction implements VoidAction
    {
        /* Pass the injected processor to the shared editor action. */
        @Inject
        public ToggleMarkAction(WordProcessor wordProcessor)
        {
            super(wordProcessor);
        }

        @Override
        public ActionResult execute()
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
                wordProcessor.queueRedraw();
            }
            return SUCCEEDED;
        }
    }

    /* Represent Cmd.SetMark from navigate.lua. */
    public static class SetMarkAction extends EditorAction implements VoidAction
    {
        /* Pass the injected processor to the shared editor action. */
        @Inject
        public SetMarkAction(WordProcessor wordProcessor)
        {
            super(wordProcessor);
        }

        @Override
        public ActionResult execute()
        {
            Document document = getCurrentDocument();
            if (document.markParagraph == -1)
                setMark(document, false);
            return SUCCEEDED;
        }
    }

    /* Represent Cmd.UnsetMark from navigate.lua. */
    public static class UnsetMarkAction extends EditorAction implements VoidAction
    {
        /* Pass the injected processor to the shared editor action. */
        @Inject
        public UnsetMarkAction(WordProcessor wordProcessor)
        {
            super(wordProcessor);
        }

        @Override
        public ActionResult execute()
        {
            Document document = getCurrentDocument();
            unsetMark(document);
            return SUCCEEDED;
        }
    }

    /* Represent Cmd.MoveWhileSelected from navigate.lua. */
    public static class MoveWhileSelectedAction extends EditorAction implements VoidAction
    {
        /* Pass the injected processor to the shared editor action. */
        @Inject
        public MoveWhileSelectedAction(WordProcessor wordProcessor)
        {
            super(wordProcessor);
        }

        @Override
        public ActionResult execute()
        {
            Document document = getCurrentDocument();
            if (document.markParagraph != -1 && !document.stickySelection)
                unsetMark(document);
            return SUCCEEDED;
        }
    }

    /* Represent Cmd.SelectWord from navigate.lua. */
    public static class SelectWordAction extends EditorAction implements VoidAction
    {
        /* Pass the injected processor to the shared editor action. */
        @Inject
        public SelectWordAction(WordProcessor wordProcessor)
        {
            super(wordProcessor);
        }

        @Override
        public ActionResult execute()
        {
            Document document = getCurrentDocument();
            unsetMark(document);
            document.cursorOffset = 0;
            setMark(document, false);
            document.cursorOffset = word(document).length();
            wordProcessor.queueRedraw();
            return SUCCEEDED;
        }
    }

    /* Represent Cmd.ChangeDocument from navigate.lua. */
    public static class ChangeDocumentAction extends EditorAction
    {
        /* Pass the injected processor to the shared editor action. */
        @Inject
        public ChangeDocumentAction(WordProcessor wordProcessor)
        {
            super(wordProcessor);
        }

        public ActionResult execute(String name)
        {
            var set = getDocumentSet();
            Document next = set.documentIndex.get(name);
            if (next == null)
            {
                /* Recover a document which exists in the list but is missing from the index. */
                for (Document document : set.documents)
                {
                    if (name.equals(document.name))
                    {
                        next = document;
                        break;
                    }
                }
                if (next == null)
                    return FAILED;
                wordProcessor.modalMessage("Document index inconsistency corrected",
                        "Something freaky happened to '" + name + "'.");
                set.documentIndex.put(name, next);
            }

            /* Ensure any housekeeping on the current document gets done. */
            if (set.current.changed)
                wordProcessor.eventBus().fireEvent(new ChangedEvent());

            /* Select, renumber and resize the requested document before repainting. */
            set.current = next;
            next.renumber();
            Action.of(WordProcessor.ResizeScreenAction.class).execute();
            wordProcessor.queueRedraw();
            return SUCCEEDED;
        }
    }

    /* Represent Cmd.Copy from navigate.lua. */
    public static class CopyAction extends EditorAction
    {
        /* Pass the injected processor to the shared editor action. */
        @Inject
        public CopyAction(WordProcessor wordProcessor)
        {
            super(wordProcessor);
        }

        public ActionResult execute(boolean keepSelection)
        {
            throw new UnsupportedOperationException("Copy is not implemented");
        }
    }

    /* Represent Cmd.Find from navigate.lua. */
    public static class FindAction extends EditorAction
    {
        /* Pass the injected processor to the shared editor action. */
        @Inject
        public FindAction(WordProcessor wordProcessor)
        {
            super(wordProcessor);
        }

        public ActionResult execute(String findText, String replaceText)
        {
            throw new UnsupportedOperationException("Find is not implemented");
        }
    }

    /* Represent Cmd.FindNext from navigate.lua. */
    public static class FindNextAction extends EditorAction implements VoidAction
    {
        /* Pass the injected processor to the shared editor action. */
        @Inject
        public FindNextAction(WordProcessor wordProcessor)
        {
            super(wordProcessor);
        }

        @Override
        public ActionResult execute()
        {
            throw new UnsupportedOperationException("FindNext is not implemented");
        }
    }

    /* Represent Cmd.SetViewMode from margin.lua. */
    public static class SetViewModeAction extends EditorAction
    {
        @Inject
        public SetViewModeAction(WordProcessor wordProcessor)
        {
            super(wordProcessor);
        }

        public ActionResult execute(int mode)
        {
            /* Describe the selected margin display. */
            String message = switch (mode)
            {
                case 1 -> "Hiding margin.";
                case 2 -> "Margin now displays paragraph styles.";
                case 3 -> "Margin now displays paragraph numbers.";
                case 4 -> "Margin now displays word counts.";
                default -> null;
            };
            if (message == null)
                return FAILED;

            /* Touch the document set, resize the paper and queue a redraw. */
            getCurrentDocument().viewMode = mode;
            getDocumentSet().changed = true;
            getDocumentSet().justChanged = true;
            Action.of(WordProcessor.ResizeScreenAction.class).execute();
            wordProcessor.nonmodalMessage(message);
            return SUCCEEDED;
        }
    }

    /* Represent Cmd.ToggleStatusBar from navigate.lua. */
    public static class ToggleStatusBarAction extends EditorAction implements VoidAction
    {
        /* Pass the injected processor to the shared editor action. */
        @Inject
        public ToggleStatusBarAction(WordProcessor wordProcessor)
        {
            super(wordProcessor);
        }

        @Override
        public ActionResult execute()
        {
            DocumentSet set = getDocumentSet();
            set.statusBar = !set.statusBar;
            wordProcessor.nonmodalMessage(set.statusBar ? "Status bar enabled." : "Status bar disabled.");
            return SUCCEEDED;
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

        @Override
        public ActionResult execute()
        {
            /* Lay out the Lua About dialogue using the default large form width. */
            String copyright = screen.useUnicode() ? "©" : "(c)";
            ui.newForm()
                    .setTitle("About WordGrinder")
                    .setHeight(12)
                    .setHelpText("press SPACE to continue")
                    .setRedraw(() -> Action.of(RedrawScreenAction.class).execute())
                    .on("KEY_RETURN", Widget.Action.CONFIRM)
                    .on("KEY_ENTER", Widget.Action.CONFIRM)
                    .on(" ", Widget.Action.CONFIRM)
                    .add(label(1, "WordGrinder " + BuildInfo.VERSION))
                    .add(label(2, copyright + " 2007-2022 David Given"))
                    .add(label(4, "File format version " + BuildInfo.FILE_FORMAT))
                    .add(label(6, "Cat vacuuming (n): pointless or otherwise inefficient"))
                    .add(label(7, "    displacement activity to avoid having to settle  "))
                    .add(label(8, "    down and do some real writing.                   "))
                    .add(label(10, "For more information, see http://cowlark.com/wordgrinder."))
                    .run();
            eventBus.fireAsyncEvent(RedrawEvent.INSTANCE);
            return SUCCEEDED;
        }

        /* Centre each label across the interior of the form. */
        private static LabelWidget label(int row, String text)
        {
            return new LabelWidget().setBounds(1, row, -1, row).setValue(text);
        }
    }
}
