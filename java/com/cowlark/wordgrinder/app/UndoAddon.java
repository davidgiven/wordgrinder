package com.cowlark.wordgrinder.app;

import com.cowlark.wordgrinder.document.Document;
import com.cowlark.wordgrinder.document.Document.ShadowDocument;
import com.cowlark.wordgrinder.ui.Command;
import com.cowlark.wordgrinder.ui.FailedActionException;
import com.cowlark.wordgrinder.ui.VoidAction;
import com.cowlark.wordgrinder.utils.Injector.Inject;
import java.util.List;

/**
 * Keeps a bounded history of paragraph and cursor snapshots for each document.
 */
public final class UndoAddon
{
    /* Lua removes slot 500 after pushing a checkpoint. */
    private static final int HISTORY_LIMIT = 499;

    @Inject
    public UndoAddon()
    {
    }

    /* Commit an undo checkpoint only when the paragraph references differ. */
    public void checkpoint(Document document)
    {
        List<ShadowDocument> undoStack = document.undoStack;
        if (!undoStack.isEmpty() && undoStack
                .getLast()
                .paragraphs()
                .equals(document.paragraphs))
            return;

        undoStack.addLast(snapshot(document));
        if (undoStack.size() > HISTORY_LIMIT)
            undoStack.removeFirst();

        /* Nuke the redo stack. */
        document.redoStack.clear();
    }

    /* Undo a change. */
    public boolean undo(Document document)
    {
        return moveChange(document, document.undoStack, document.redoStack);
    }

    /* Redo an undone change. */
    public boolean redo(Document document)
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
        ShadowDocument previous = source.removeLast();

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

    /* Commit an undo checkpoint before an editing command. */
    public static class CheckpointAction implements VoidAction
    {
        private final WordProcessor wordProcessor;
        private final UndoAddon addon;

        @Inject
        public CheckpointAction(WordProcessor wordProcessor, UndoAddon addon)
        {
            this.wordProcessor = wordProcessor;
            this.addon = addon;
        }

        @Override
        @Command
        public void execute()
        {
            addon.checkpoint(wordProcessor.getCurrentDocument());
        }
    }

    /* Undo a change and report what's left in the undo buffer. */
    public static class UndoAction implements VoidAction
    {
        private final WordProcessor wordProcessor;
        private final UndoAddon addon;

        @Inject
        public UndoAction(WordProcessor wordProcessor, UndoAddon addon)
        {
            this.wordProcessor = wordProcessor;
            this.addon = addon;
        }

        @Override
        @Command
        public void execute() throws FailedActionException
        {
            Document document = wordProcessor.getCurrentDocument();
            if (!addon.undo(document))
            {
                wordProcessor.nonmodalMessage("Nothing left to undo");
                throw new FailedActionException();
            }

            wordProcessor.textChanged();
            wordProcessor.nonmodalMessage("Undone (" + document.undoStack.size() + " left in undo buffer)");
        }
    }

    /* Redo an undone change and report what's left in the redo buffer. */
    public static class RedoAction implements VoidAction
    {
        private final WordProcessor wordProcessor;
        private final UndoAddon addon;

        @Inject
        public RedoAction(WordProcessor wordProcessor, UndoAddon addon)
        {
            this.wordProcessor = wordProcessor;
            this.addon = addon;
        }

        @Override
        @Command
        public void execute() throws FailedActionException
        {
            Document document = wordProcessor.getCurrentDocument();
            if (!addon.redo(document))
            {
                wordProcessor.nonmodalMessage("Nothing left to redo");
                throw new FailedActionException();
            }

            wordProcessor.textChanged();
            wordProcessor.nonmodalMessage("Redone (" + document.redoStack.size() + " left in redo buffer)");
        }
    }
}
