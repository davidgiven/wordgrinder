package com.cowlark.wordgrinder.addons.undo;

import com.cowlark.wordgrinder.document.Document;
import com.cowlark.wordgrinder.document.Document.ShadowDocument;
import com.cowlark.wordgrinder.ui.VoidAction;
import com.cowlark.wordgrinder.utils.Injector.Inject;
import java.util.List;

import static com.cowlark.wordgrinder.ui.Action.ActionResult.FAILED;
import static com.cowlark.wordgrinder.ui.Action.ActionResult.SUCCEEDED;

/** Keeps a bounded history of paragraph and cursor snapshots for each document. */
public final class UndoAddon
{
    /* Lua removes slot 500 after pushing a checkpoint. */
    private static final int HISTORY_LIMIT = 499;

    /** Editor services used when running history commands. */
    public interface Editor
    {
        Document getCurrentDocument();

        void documentHistoryRestored();

        void nonmodalMessage(String text);
    }

    /* Commit an undo checkpoint before an editing command. */
    public static class CheckpointAction implements VoidAction
    {
        private final Editor editor;

        @Inject
        public CheckpointAction(Editor editor)
        {
            this.editor = editor;
        }

        @Override
        public ActionResult execute()
        {
            checkpoint(editor.getCurrentDocument());
            return SUCCEEDED;
        }
    }

    /* Undo a change and report what's left in the undo buffer. */
    public static class UndoAction implements VoidAction
    {
        private final Editor editor;

        @Inject
        public UndoAction(Editor editor)
        {
            this.editor = editor;
        }

        @Override
        public ActionResult execute()
        {
            var document = editor.getCurrentDocument();
            if (!undo(document))
            {
                editor.nonmodalMessage("Nothing left to undo");
                return FAILED;
            }

            editor.documentHistoryRestored();
            editor.nonmodalMessage("Undone (" + document.undoStack.size() + " left in undo buffer)");
            return SUCCEEDED;
        }
    }

    /* Redo an undone change and report what's left in the redo buffer. */
    public static class RedoAction implements VoidAction
    {
        private final Editor editor;

        @Inject
        public RedoAction(Editor editor)
        {
            this.editor = editor;
        }

        @Override
        public ActionResult execute()
        {
            var document = editor.getCurrentDocument();
            if (!redo(document))
            {
                editor.nonmodalMessage("Nothing left to redo");
                return FAILED;
            }

            editor.documentHistoryRestored();
            editor.nonmodalMessage("Redone (" + document.redoStack.size() + " left in redo buffer)");
            return SUCCEEDED;
        }
    }

    /* Commit an undo checkpoint only when the paragraph references differ. */
    public static void checkpoint(Document document)
    {
        var undoStack = document.undoStack;
        if (!undoStack.isEmpty() && undoStack.getLast().paragraphs().equals(document.paragraphs))
            return;

        undoStack.addLast(snapshot(document));
        if (undoStack.size() > HISTORY_LIMIT)
            undoStack.removeFirst();

        /* Nuke the redo stack. */
        document.redoStack.clear();
    }

    /* Undo a change. */
    public static boolean undo(Document document)
    {
        return moveChange(document, document.undoStack, document.redoStack);
    }

    /* Redo an undone change. */
    public static boolean redo(Document document)
    {
        return moveChange(document, document.redoStack, document.undoStack);
    }

    /* Copy the paragraph references and cursor position. Edits replace whole paragraphs. */
    private static ShadowDocument snapshot(Document document)
    {
        return new ShadowDocument(List.copyOf(document.paragraphs),
                document.cursorParagraph, document.cursorWord, document.cursorOffset);
    }

    /* Save the current state to the opposite stack before restoring the top snapshot. */
    private static boolean moveChange(Document document, List<ShadowDocument> source,
            List<ShadowDocument> destination)
    {
        if (source.isEmpty())
            return false;

        destination.addLast(snapshot(document));
        var previous = source.removeLast();

        /* Restore paragraphs and cursor and clear the selection. */
        document.paragraphs.clear();
        document.paragraphs.addAll(previous.paragraphs());
        document.cursorParagraph = previous.cursorParagraph();
        document.cursorWord = previous.cursorWord();
        document.cursorOffset = previous.cursorOffset();
        document.markParagraph = -1;
        document.markWord = -1;
        document.markOffset = -1;
        document.stickySelection = false;
        return true;
    }
}
