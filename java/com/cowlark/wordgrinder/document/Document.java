package com.cowlark.wordgrinder.document;

import com.cowlark.wordgrinder.fileio.Dumpable;
import com.cowlark.wordgrinder.fileio.DumpableValue;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static java.lang.Math.max;

/**
 * The stored and transient state of a document. Position fields use zero-based indices.
 */
public class Document
{
    /* Share the normal paragraph style among newly created documents. */
    private static final DocumentStyle DEFAULT_STYLE =
            DocumentStyle
                    .builder("Plain text", "P")
                    .setAbove(1)
                    .setBelow(1)
                    .setFirstIndent(0)
                    .build();
    public final List<ShadowDocument> undoStack = new ArrayList<>();
    public final List<ShadowDocument> redoStack = new ArrayList<>();
    /* Store the document's paragraphs and view settings. */
    @Dumpable public List<Paragraph> paragraphs = new ArrayList<>();
    @Dumpable public String name;
    @Dumpable("wordcount") public int wordCount;
    @Dumpable("viewmode") public ViewMode viewMode = ViewMode.HIDDEN;
    @Dumpable public int margin;
    /* Store the cursor and selection mode. */
    @Dumpable(value = "cp", oneOffset = true) public int cursorParagraph;
    @Dumpable(value = "cw", oneOffset = true) public int cursorWord;
    @Dumpable(value = "co", oneOffset = true) public int cursorOffset;
    @Dumpable("sticky_selection") public boolean stickySelection;
    /* Use -1 for an unset mark and zero-based coordinates for a set mark. */
    @Dumpable(value = "mp", oneOffset = true) public int markParagraph = -1;
    @Dumpable(value = "mw", oneOffset = true) public int markWord = -1;
    @Dumpable(value = "mo", oneOffset = true) public int markOffset = -1;
    /* Keep change tracking and undo history in memory. */
    public boolean changed;
    /* Cache viewport positions, using -1 for an unset position. */
    public int wrapWidth;
    public int topParagraph = -1;
    public int topWord = -1;
    public int bottomParagraph = -1;
    public int bottomWord = -1;
    public int redrawParagraph = -1;
    public int redrawWord = -1;
    private boolean fullStopSpaces;

    /**
     * Starts the cursor in a single blank paragraph containing one empty word.
     */
    Document()
    {
        paragraphs.add(Paragraph
                .builder()
                .setDocumentStyle(DEFAULT_STYLE.name())
                .setWords("")
                .build());
    }

    /* Create a document that does not belong to a set, such as a clipboard fragment. */
    public static Document createDetached()
    {
        return new Document();
    }

    /* Preserve the saved style name even when the editor has no definition for it. */
    private static DocumentStyle resolveStyle(Paragraph paragraph, Map<String, DocumentStyle> styles)
    {
        DocumentStyle style = styles.get(paragraph.style());
        return style != null ? style : styles.getOrDefault(DEFAULT_STYLE.name(), DEFAULT_STYLE);
    }

    /**
     * Stores the width used when paragraphs are wrapped on demand.
     */
    public void wrap(int width)
    {
        wrapWidth = width;
    }

    /**
     * Updates the document layout with the current sentence spacing preference.
     */
    public void wrap(int width, boolean fullStopSpaces)
    {
        wrap(width);
        this.fullStopSpaces = fullStopSpaces;
    }

    /**
     * Resolves a paragraph's style, using plain text for an unrecognised name.
     */
    public DocumentStyle styleAt(int paragraph, Map<String, DocumentStyle> styles)
    {
        return resolveStyle(paragraphs.get(paragraph), styles);
    }

    /**
     * Wraps a paragraph using the current document layout.
     */
    public Paragraph.WrapData wrapParagraph(int paragraph, Map<String, DocumentStyle> styles)
    {
        DocumentStyle style = styleAt(paragraph, styles);
        int firstIndent = style.firstIndent() == null ? style.indent() : style.firstIndent();
        return paragraphs
                .get(paragraph)
                .wrap(wrapWidth, fullStopSpaces, firstIndent, style.indent());
    }

    /**
     * Calculates the space above this paragraph.
     */
    public int spaceAbove(int paragraph, Map<String, DocumentStyle> styles)
    {
        int belowPrevious = paragraph > 0 ? styleAt(paragraph - 1, styles).below() : 0;
        return max(styleAt(paragraph, styles).above(), belowPrevious);
    }

    /**
     * Calculates the space below this paragraph.
     */
    public int spaceBelow(int paragraph, Map<String, DocumentStyle> styles)
    {
        int aboveNext = paragraph + 1 < paragraphs.size() ? styleAt(paragraph + 1, styles).above() : 0;
        return max(styleAt(paragraph, styles).below(), aboveNext);
    }

    /**
     * Recounts words without requiring the editor's style definitions.
     */
    public void recountWords()
    {
        int count = 0;
        for (Paragraph paragraph : paragraphs)
            count += paragraph
                    .words()
                    .size();
        wordCount = count;
    }

    /**
     * Updates the word count and assigns numbers to numbered list paragraphs.
     */
    public void renumber(Map<String, DocumentStyle> styles)
    {
        /* Count every stored word and restart numbering after a non-list paragraph. */
        int count = 0;
        int nextNumber = 1;
        for (Paragraph paragraph : paragraphs)
        {
            count += paragraph
                    .words()
                    .size();
            DocumentStyle style = resolveStyle(paragraph, styles);
            if (style.numbered())
                paragraph.number = nextNumber++;
            else if (!style.list())
                nextNumber = 1;
        }
        wordCount = count;
    }

    /* Retain the margin mode numbers used by Lua save files. */
    public enum ViewMode
    {
        @DumpableValue(1) HIDDEN,
        @DumpableValue(2) PARAGRAPH_STYLES,
        @DumpableValue(3) PARAGRAPH_NUMBERS,
        @DumpableValue(4) WORD_COUNTS
    }

    /**
     * An undo or redo snapshot containing paragraphs and a cursor position.
     */
    public record ShadowDocument(List<Paragraph> paragraphs, int cursorParagraph, int cursorWord, int cursorOffset)
    {
    }
}
