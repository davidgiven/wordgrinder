/* © 2008 David Given.
 * WordGrinder is licensed under the MIT open source licence. See COPYING.
 */
package com.cowlark.wordgrinder.app;

import com.cowlark.wordgrinder.document.Document;
import com.cowlark.wordgrinder.document.DocumentSet;
import com.cowlark.wordgrinder.eventbus.ChangedEvent;
import com.cowlark.wordgrinder.ui.Action;
import com.cowlark.wordgrinder.ui.BrowserWidget;
import com.cowlark.wordgrinder.ui.Form;
import com.cowlark.wordgrinder.ui.LabelWidget;
import com.cowlark.wordgrinder.ui.TextFieldWidget;
import com.cowlark.wordgrinder.ui.VoidAction;
import com.cowlark.wordgrinder.ui.Widget;
import com.cowlark.wordgrinder.ui.WrappedLabelWidget;
import com.cowlark.wordgrinder.utils.Injector.Inject;

import java.util.ArrayList;
import java.util.Collections;

import org.jspecify.annotations.Nullable;

import static com.cowlark.wordgrinder.ui.Action.ActionResult.FAILED;
import static com.cowlark.wordgrinder.ui.Action.ActionResult.SUCCEEDED;
import static com.cowlark.wordgrinder.ui.Widget.Action.CANCEL;
import static com.cowlark.wordgrinder.ui.Widget.Action.CONFIRM;

/**
 * Commands for managing the documents in the active set.
 */
public final class DocumentSetActions
{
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

            return select(next);
        }

        /* Select by identity when the caller already has the document. */
        private ActionResult select(Document next)
        {
            var set = getDocumentSet();
            /* Ensure any housekeeping on the current document gets done. */
            if (set.current.changed)
                wordProcessor
                        .eventBus()
                        .fireEvent(new ChangedEvent());

            /* Select, renumber and resize the requested document before repainting. */
            set.current = next;
            next.renumber(wordProcessor.getDocumentStyles());
            Action
                    .of(WordProcessor.ResizeScreenAction.class)
                    .execute();
            wordProcessor.queueRedraw();
            return SUCCEEDED;
        }
    }

    /* Add a blank document and make it current, as in docsetman.lua. */
    public static class AddBlankDocumentAction extends EditorAction implements VoidAction
    {
        @Inject
        public AddBlankDocumentAction(WordProcessor wordProcessor)
        {
            super(wordProcessor);
        }

        @Override
        public ActionResult execute()
        {
            return execute(promptForName(wordProcessor, "Name of new document?",
                    "Please enter the new document name:", ""));
        }

        public ActionResult execute(@Nullable String name)
        {
            /* Check the name before changing either the list or the index. */
            if (name == null || name.isEmpty())
                return FAILED;
            var set = getDocumentSet();
            if (nameInUse(wordProcessor, name))
                return FAILED;

            /* Append the new document and run the normal selection housekeeping. */
            var document = new Document();
            document.name = name;
            set.documents.add(document);
            set.documentIndex.put(name, document);
            set.touch();
            return Action
                    .of(ChangeDocumentAction.class)
                    .select(document);
        }
    }

    /* Browse and edit the ordered document list in a modal form. */
    public static class ManageDocumentsAction extends EditorAction implements VoidAction
    {
        @Inject
        public ManageDocumentsAction(WordProcessor wordProcessor)
        {
            super(wordProcessor);
        }

        @Override
        public ActionResult execute()
        {
            /* Switch the document behind the dialogue whenever the selection changes. */
            DocumentSet set = getDocumentSet();
            ChangeDocumentAction changeDocument = Action.of(ChangeDocumentAction.class);
            BrowserWidget browser = new BrowserWidget()
            {
                @Override
                public Widget.Action changed()
                {
                    changeDocument.select(set.documents.get(cursor));
                    return Widget.Action.REDRAW;
                }
            }.setBounds(1, 2, -1, -4);

            /* Reopen the form after each edit so its list reflects the new order and names. */
            Form form = wordProcessor
                    .ui()
                    .newForm()
                    .setTitle("Document Manager")
                    .setRedraw(DocumentSetActions::redraw)
                    .on("KEY_RETURN", CANCEL)
                    .on("KEY_ENTER", CANCEL)
                    .add(label(1, "Select document:"))
                    .add(label(-3, "U: Move document up              R: Rename document"))
                    .add(label(-2, "D: Move document down            X: Delete document"))
                    .add(label(-1, "N: Create blank document     RETURN, ^C: Close dialogue"))
                    .add(browser);
            for (String key : new String[]{"u", "U", "d", "D", "r", "R", "x", "X", "n", "N"})
                form.on(key, (ignored, pressed) -> switch (Character.toLowerCase(pressed.charAt(0)))
                {
                    case 'u' -> move(-1);
                    case 'd' -> move(1);
                    case 'r' -> rename();
                    case 'x' -> delete(changeDocument);
                    default ->
                    {
                        Action
                                .of(AddBlankDocumentAction.class)
                                .execute();
                        yield CONFIRM;
                    }
                });

            /* Keep the current document selected across edits. */
            do
            {
                var items = new ArrayList<BrowserWidget.Item>();
                for (Document document : set.documents)
                    items.add(new BrowserWidget.Item("", displayName(document), null));
                browser
                        .setData(items)
                        .setCursor(set.documents.indexOf(set.current));
            }
            while (form.run());

            wordProcessor.queueRedraw();
            return SUCCEEDED;
        }

        /* Move the current document by one slot, stopping at either end. */
        private Widget.Action move(int direction)
        {
            var set = getDocumentSet();
            int from = set.documents.indexOf(set.current);
            int to = from + direction;
            if (to < 0 || to >= set.documents.size())
                return Widget.Action.NOP;
            Collections.swap(set.documents, from, to);
            set.touch();
            return CONFIRM;
        }

        /* Update both the document and its name index after a confirmed rename. */
        private Widget.Action rename()
        {
            var set = getDocumentSet();
            var document = set.current;
            String name = promptForName(wordProcessor, "Change name of current document",
                    "Please enter the new document name:", document.name == null ? "" : document.name);
            if (name != null && !name.equals(document.name) && !nameInUse(wordProcessor, name))
            {
                set.documentIndex.remove(document.name, document);
                document.name = name;
                set.documentIndex.put(name, document);
                set.touch();
            }
            return CONFIRM;
        }

        /* Select the next document after deletion, or the previous one at the end. */
        private Widget.Action delete(ChangeDocumentAction changeDocument)
        {
            var set = getDocumentSet();
            if (set.documents.size() == 1)
            {
                wordProcessor.modalMessage("Unable to delete document",
                        "You can't delete the last document from the document set.");
                return CONFIRM;
            }

            /* Match Lua's close behaviour when the deletion is declined. */
            var document = set.current;
            if (!confirmDeletion(wordProcessor, document))
                return CANCEL;
            int index = set.documents.indexOf(document);
            set.documents.remove(index);
            set.documentIndex.remove(document.name, document);
            set.touch();
            changeDocument.select(set.documents.get(Math.min(index, set.documents.size() - 1)));
            return CONFIRM;
        }
    }

    /* Use the same redraw callback for the manager and its nested dialogues. */
    private static void redraw()
    {
        Action
                .of(RedrawScreenAction.class)
                .execute();
    }

    private static LabelWidget label(int row, String text)
    {
        return new LabelWidget()
                .setBounds(1, row, -1, row)
                .setValue(text);
    }

    private static String displayName(Document document)
    {
        return document.name == null ? "(unnamed)" : document.name;
    }

    /* Report a duplicate before changing the document index. */
    private static boolean nameInUse(WordProcessor wordProcessor, String name)
    {
        if (!wordProcessor.getDocumentSet().documentIndex.containsKey(name))
            return false;
        wordProcessor.modalMessage("Name in use",
                "Sorry! There's already a document with that name in this document set.");
        return true;
    }

    /* Prompt for a name using the layout of Lua's PromptForString. */
    private static @Nullable String promptForName(WordProcessor wordProcessor,
            String title, String message, String initialValue)
    {
        var field = new TextFieldWidget()
                .setBounds(1, -4, -1, -3)
                .setValue(initialValue);
        boolean confirmed = wordProcessor
                .ui()
                .newForm()
                .setTitle(title)
                .setHeight(4)
                .setStretchy(true)
                .setRedraw(DocumentSetActions::redraw)
                .setHelpText("RETURN to confirm, ESCAPE to cancel")
                .on("KEY_RETURN", CONFIRM)
                .on("KEY_ENTER", CONFIRM)
                .add(new WrappedLabelWidget()
                        .setBounds(1, 1, -1, -6)
                        .setValue(message))
                .add(field)
                .run();
        wordProcessor.queueRedraw();
        return confirmed ? field.value : null;
    }

    /* Require explicit confirmation before removing a document. */
    private static boolean confirmDeletion(WordProcessor wordProcessor, Document document)
    {
        return wordProcessor
                .ui()
                .newForm()
                .setTitle("Delete this document?")
                .setHeight(2)
                .setStretchy(true)
                .setRedraw(DocumentSetActions::redraw)
                .setHelpText("Y for yes, N for no, or ESCAPE to cancel")
                .on("y", CONFIRM)
                .on("Y", CONFIRM)
                .on("n", CANCEL)
                .on("N", CANCEL)
                .add(new WrappedLabelWidget()
                        .setBounds(1, 1, -1, -3)
                        .setValue(
                                "Are you sure you want to delete the document '" + displayName(document)
                                        + "'? It will be removed from the current document set, and will be gone forever."))
                .run();
    }
}
