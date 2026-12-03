/* © 2008 David Given.
 * WordGrinder is licensed under the MIT open source licence. See COPYING.
 */
package com.cowlark.wordgrinder.app;

import com.cowlark.wordgrinder.document.Document;
import com.cowlark.wordgrinder.document.DocumentSet;
import com.cowlark.wordgrinder.eventbus.ChangedEvent;
import com.cowlark.wordgrinder.ui.Action;
import com.cowlark.wordgrinder.ui.BrowserWidget;
import com.cowlark.wordgrinder.ui.FailedActionException;
import com.cowlark.wordgrinder.ui.Form;
import com.cowlark.wordgrinder.ui.LabelWidget;
import com.cowlark.wordgrinder.ui.TextFieldWidget;
import com.cowlark.wordgrinder.ui.VoidAction;
import com.cowlark.wordgrinder.ui.Widget;
import com.cowlark.wordgrinder.ui.WrappedLabelWidget;
import com.cowlark.wordgrinder.utils.Injector.Inject;
import org.jspecify.annotations.Nullable;
import java.util.Collections;

import static com.cowlark.wordgrinder.ui.BrowserWidget.itemOf;
import static com.cowlark.wordgrinder.ui.Widget.Action.CANCEL;
import static com.cowlark.wordgrinder.ui.Widget.Action.CONFIRM;
import static com.google.common.collect.ImmutableList.toImmutableList;

/**
 * Commands for managing the documents in the active set.
 */
public final class DocumentSetActions
{
    /* Represent Cmd.ChangeDocument from navigate.lua. */
    public static class ChangeDocumentAction extends AbstractEditorAction
    {
        /* Pass the injected processor to the shared editor action. */
        @Inject
        public ChangeDocumentAction(WordProcessor wordProcessor)
        {
            super(wordProcessor);
        }

        public void execute(String name) throws FailedActionException
        {
            var ds = getDocumentSet();
            Document next = ds.documentIndex.get(name);
            if (next == null)
            {
                /* Recover a document which exists in the list but is missing from the index. */
                for (Document document : ds.documents)
                {
                    if (name.equals(document.name))
                    {
                        next = document;
                        break;
                    }
                }
                if (next == null)
                    throw new FailedActionException();
                wordProcessor.modalMessage("Document index inconsistency corrected",
                        "Something freaky happened to '" + name + "'.");
                ds.documentIndex.put(name, next);
            }

            select(next);
        }

        /* Select by identity when the caller already has the document. */
        private void select(Document next)
        {
            var ds = getDocumentSet();
            /* Ensure any housekeeping on the current document gets done. */
            if (ds.current.changed)
                wordProcessor
                        .eventBus()
                        .fireEvent(new ChangedEvent());

            /* Select, renumber and resize the requested document before repainting. */
            ds.current = next;
            next.renumber(wordProcessor.getDocumentStyles());
            Action
                    .of(WordProcessor.ResizeScreenAction.class)
                    .execute();
            queueAsyncRedraw();
        }
    }

    /* Add a blank document and make it current, as in docsetman.lua. */
    public static class AddBlankDocumentAction extends AbstractEditorAction implements VoidAction
    {
        @Inject
        public AddBlankDocumentAction(WordProcessor wordProcessor)
        {
            super(wordProcessor);
        }

        @Override
        public void execute() throws FailedActionException
        {
            execute(promptForName(wordProcessor, "Name of new document?", "Please enter the new document name:", ""));
        }

        public void execute(@Nullable String name) throws FailedActionException
        {
            /* Check the name before changing either the list or the index. */
            if (name == null || name.isEmpty())
                throw new FailedActionException();
            var ds = getDocumentSet();
            if (nameInUse(wordProcessor, name))
                throw new FailedActionException();

            /* Append the new document and run the normal selection housekeeping. */
            var document = new Document();
            document.name = name;
            ds.documents.add(document);
            ds.documentIndex.put(name, document);
            ds.touch();
            Action
                    .of(ChangeDocumentAction.class)
                    .select(document);
        }
    }

    /* Browse and edit the ordered document list in a modal form. */
    public static class ManageDocumentsAction extends AbstractEditorAction implements VoidAction
    {
        @Inject
        public ManageDocumentsAction(WordProcessor wordProcessor)
        {
            super(wordProcessor);
        }

        @Override
        public void execute()
        {
            /* Switch the document behind the dialogue whenever the selection changes. */
            DocumentSet ds = getDocumentSet();
            ChangeDocumentAction changeDocument = Action.of(ChangeDocumentAction.class);
            BrowserWidget<Document> browser = new BrowserWidget<Document>()
            {
                @Override
                public Widget.Action changed()
                {
                    var selected = getSelectedItem();
                    if (selected == null)
                        return Widget.Action.NOP;
                    changeDocument.select(selected.data());
                    return Widget.Action.REDRAW;
                }
            }.setBounds(1, 2, -1, -4);

            /* Reopen the form after each edit so its list reflects the new order and names. */
            Form form = wordProcessor
                    .ui()
                    .newForm()
                    .setTitle("Document Manager")
                    .setRedraw(this::redrawNow)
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
                        try
                        {
                            Action
                                    .of(AddBlankDocumentAction.class)
                                    .execute();
                        }
                        catch (FailedActionException e)
                        {
                            if (e.getMessage() != null)
                                wordProcessor.nonmodalMessage(e.getMessage());
                        }
                        yield CONFIRM;
                    }
                });

            /* Keep the current document selected across edits. */
            do
            {
                browser
                        .setData(ds.documents
                                .stream()
                                .map(doc -> itemOf(doc, displayName(doc), null))
                                .collect(toImmutableList()))
                        .setCursor(ds.documents.indexOf(ds.current));
            } while (form.run());

            queueAsyncRedraw();
        }

        /* Move the current document by one slot, stopping at either end. */
        private Widget.Action move(int direction)
        {
            var ds = getDocumentSet();
            int from = ds.documents.indexOf(ds.current);
            int to = from + direction;
            if (to < 0 || to >= ds.documents.size())
                return Widget.Action.NOP;
            Collections.swap(ds.documents, from, to);
            ds.touch();
            return CONFIRM;
        }

        /* Update both the document and its name index after a confirmed rename. */
        private Widget.Action rename()
        {
            var ds = getDocumentSet();
            var document = ds.current;
            String name = promptForName(wordProcessor,
                    "Change name of current document",
                    "Please enter the new document name:",
                    document.name == null ? "" : document.name);
            if (name != null && !name.equals(document.name) && !nameInUse(wordProcessor, name))
            {
                ds.documentIndex.remove(document.name, document);
                document.name = name;
                ds.documentIndex.put(name, document);
                ds.touch();
            }
            return CONFIRM;
        }

        /* Select the next document after deletion, or the previous one at the end. */
        private Widget.Action delete(ChangeDocumentAction changeDocument)
        {
            var ds = getDocumentSet();
            if (ds.documents.size() == 1)
            {
                wordProcessor.modalMessage("Unable to delete document",
                        "You can't delete the last document from the document set.");
                return CONFIRM;
            }

            /* Match Lua's close behaviour when the deletion is declined. */
            var document = ds.current;
            if (!confirmDeletion(wordProcessor, document))
                return CANCEL;
            int index = ds.documents.indexOf(document);
            ds.documents.remove(index);
            ds.documentIndex.remove(document.name, document);
            ds.touch();
            changeDocument.select(ds.documents.get(Math.min(index, ds.documents.size() - 1)));
            return CONFIRM;
        }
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
    private static @Nullable String promptForName(WordProcessor wordProcessor, String title, String message, String initialValue)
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
                .setRedraw(() -> AbstractEditorAction.redrawNow(wordProcessor.eventBus()))
                .setHelpText("RETURN to confirm, ESCAPE to cancel")
                .on("KEY_RETURN", CONFIRM)
                .on("KEY_ENTER", CONFIRM)
                .add(new WrappedLabelWidget()
                        .setBounds(1, 1, -1, -6)
                        .setValue(message))
                .add(field)
                .run();
        AbstractEditorAction.queueAsyncRedraw(wordProcessor.eventBus());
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
                .setRedraw(() -> AbstractEditorAction.redrawNow(wordProcessor.eventBus()))
                .setHelpText("Y for yes, N for no, or ESCAPE to cancel")
                .on("y", CONFIRM)
                .on("Y", CONFIRM)
                .on("n", CANCEL)
                .on("N", CANCEL)
                .add(new WrappedLabelWidget()
                        .setBounds(1, 1, -1, -3)
                        .setValue("Are you sure you want to delete the document '" + displayName(document) + "'? It will be removed from the current document set, and will be gone forever."))
                .run();
    }
}
