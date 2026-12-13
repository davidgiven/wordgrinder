package com.cowlark.wordgrinder.document;

import com.cowlark.wordgrinder.fileio.Dumpable;
import com.cowlark.wordgrinder.fileio.DumpableValue;
import com.google.common.base.Preconditions;
import lombok.Getter;
import lombok.Setter;
import org.jspecify.annotations.Nullable;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;
import java.util.Map;

import static java.lang.Math.max;

/**
 * The stored and transient state of a document. Position fields use zero-based indices.
 */
public class Document
{
    @Dumpable private final List<Paragraph> paragraphs = new ArrayList<>();
    @Dumpable @Getter private String name;
    @Dumpable("wordcount") @Getter private int wordCount;
    @Dumpable("viewmode") @Getter @Setter private ViewMode viewMode = ViewMode.HIDDEN;
    @Dumpable @Getter @Setter private int margin;
    @Dumpable(value = "cp", oneOffset = true) private int cursorParagraph;
    @Dumpable(value = "cw", oneOffset = true) private int cursorWord;
    @Dumpable(value = "co", oneOffset = true) private int cursorOffset;
    @Dumpable("sticky_selection") @Getter @Setter private boolean stickySelection;
    @Dumpable(value = "mp", oneOffset = true) private int markParagraph = -1;
    @Dumpable(value = "mw", oneOffset = true) private int markWord = -1;
    @Dumpable(value = "mo", oneOffset = true) private int markOffset = -1;

    /* Keep a live, read-only view of the document's paragraphs. */
    private final List<Paragraph> paragraphView = Collections.unmodifiableList(paragraphs);

    /* Share the normal paragraph style among newly created documents. */
    private static final DocumentStyle DEFAULT_STYLE =
            DocumentStyle
                    .builder("Plain text", "P")
                    .setAbove(1)
                    .setBelow(1)
                    .setFirstIndent(0)
                    .build();

    /* Keep change tracking and undo history in memory. */
    public boolean changed;
    public final List<ShadowDocument> undoStack = new ArrayList<>();
    public final List<ShadowDocument> redoStack = new ArrayList<>();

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
    Document(String name)
    {
        setName(name);
        paragraphs.add(Paragraph
                .builder()
                .setDocumentStyle(DEFAULT_STYLE.name())
                .setWords("")
                .build());
    }

    /* Keep every document named, including detached documents. */
    public void setName(String name)
    {
        Preconditions.checkNotNull(name);
        this.name = name;
    }

    /* Return the paragraphs in document order. */
    public List<Paragraph> getParagraphs()
    {
        return paragraphView;
    }

    /* Add a paragraph at the end of the document. */
    public void addParagraph(Paragraph paragraph)
    {
        paragraphs.add(paragraph);
    }

    /* Insert a paragraph before the given index. */
    public void insertParagraph(int index, Paragraph paragraph)
    {
        paragraphs.add(index, paragraph);
    }

    /* Append a group of paragraphs in order. */
    public void addParagraphs(Collection<? extends Paragraph> additions)
    {
        paragraphs.addAll(additions);
    }

    /* Insert a group of paragraphs before the given index. */
    public void insertParagraph(int index, Collection<? extends Paragraph> additions)
    {
        paragraphs.addAll(index, additions);
    }

    /* Replace the paragraph at the given index. */
    public void setParagraph(int index, Paragraph paragraph)
    {
        paragraphs.set(index, paragraph);
    }

    /* Replace the contents, allowing the input to be a view of this document. */
    public void setParagraphs(Collection<? extends Paragraph> replacement)
    {
        List<Paragraph> copy = new ArrayList<>(replacement);
        paragraphs.clear();
        paragraphs.addAll(copy);
    }

    /* Remove one paragraph at the given index. */
    public void removeParagraph(int index)
    {
        paragraphs.remove(index);
    }

    /* Remove the paragraphs in the given half-open range. */
    public void removeParagraphs(int start, int end)
    {
        paragraphs.subList(start, end).clear();
    }

    /* Clear the document before filling it with new paragraphs. */
    public void clearParagraphs()
    {
        paragraphs.clear();
    }

    /* Read the cursor as a single position. */
    public Position getCursor()
    {
        return new Position(cursorParagraph, cursorWord, cursorOffset);
    }

    /* Update all cursor coordinates together. */
    public void setCursor(Position cursor)
    {
        cursorParagraph = cursor.paragraph();
        cursorWord = cursor.word();
        cursorOffset = cursor.offset();
    }

    /* An unset mark has no position. */
    public @Nullable Position getMark()
    {
        return markParagraph < 0 ? null : new Position(markParagraph, markWord, markOffset);
    }

    /* Keep the on-disk sentinel values when clearing a mark. */
    public void setMark(@Nullable Position mark)
    {
        markParagraph = mark == null ? -1 : mark.paragraph();
        markWord = mark == null ? -1 : mark.word();
        markOffset = mark == null ? -1 : mark.offset();
    }

    /* Create a document that does not belong to a set, such as a clipboard fragment. */
    public static Document createDetached(String name)
    {
        return new Document(name);
    }

    /* Preserve the saved style name even when the editor has no definition for it. */
    private static DocumentStyle resolveStyle(Paragraph paragraph, Map<String, DocumentStyle> styles)
    {
        DocumentStyle style = styles.get(paragraph.getStyle());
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
                    .getWords()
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
                    .getWords()
                    .size();
            DocumentStyle style = resolveStyle(paragraph, styles);
            if (style.numbered())
                paragraph.setNumber(nextNumber++);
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
