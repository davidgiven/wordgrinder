package com.cowlark.wordgrinder.app;

import com.cowlark.wordgrinder.app.RedrawScreenAction.LinePosition;
import com.cowlark.wordgrinder.app.statusbar_charstyle.StatusbarCharStyleAddon;
import com.cowlark.wordgrinder.document.Document;
import com.cowlark.wordgrinder.document.DocumentSet;
import com.cowlark.wordgrinder.document.DocumentStyle;
import org.jspecify.annotations.Nullable;
import java.util.List;
import java.util.Map;

/**
 * Operations provided by the active editor to commands and add-ons.
 */
public interface WordProcessor
{
    /**
     * Returns the document set owned by this editor.
     */
    DocumentSet getDocumentSet();

    /**
     * Returns the current selection in the document set.
     */
    Document getCurrentDocument();

    /* Supply the persisted paths for the recent-document submenu. */
    List<String> recentDocuments();

    /**
     * Installs a prepared document set and refreshes its editor state.
     */
    void changeDocumentSet(DocumentSet ds);

    /**
     * Returns the document styles by name in their display order.
     */
    Map<String, DocumentStyle> getDocumentStyles();

    /**
     * Rebuilds the style registry using the current look-and-feel settings.
     */
    void updateDocumentStyles();

    /* Apply appearance changes and refresh the active document's layout. */
    void applyLookAndFeel();

    /* Update the active document's derived data and display after a text edit. */
    void textChanged();

    /**
     * Adds a transient message and schedules its display.
     */
    void nonmodalMessage(String text);

    /* Allow editing commands to read or override the current typing style. */
    StatusbarCharStyleAddon charStyle();

    /**
     * Clears messages after input other than a resize event, matching Lua.
     */
    void resetNonmodalMessages();

    /* Share pending messages with the redraw action. */
    List<String> messages();

    /* Publish the document positions from the latest redraw. */
    void setLineIndex(@Nullable LinePosition[] lineIndex);

    /* Look up the closest document row at or above the supplied screen row. */
    @Nullable LinePosition getPositionOfLine(int y);

    /* Use the existing form widgets for the recoverable internal-error dialogue. */
    void modalMessage(String title, String text);

    /**
     * Runs the main input loop on an already initialised screen, recovering from exceptions.
     */
    void run();

    void run(@Nullable String filename, boolean createIfMissing);
}
