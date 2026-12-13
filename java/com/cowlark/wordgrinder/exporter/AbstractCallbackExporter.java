/* © 2008 David Given.
 * WordGrinder is licensed under the MIT open source licence. See COPYING.
 */
package com.cowlark.wordgrinder.exporter;

import com.cowlark.wordgrinder.document.Document;
import com.cowlark.wordgrinder.document.DocumentStyle;
import com.cowlark.wordgrinder.document.DocumentStylesSupplier;
import com.cowlark.wordgrinder.document.Paragraph;
import com.cowlark.wordgrinder.document.Word;
import java.io.IOException;
import java.io.Writer;
import java.util.List;
import java.util.Map;

/**
 * Renders a document through format-specific callbacks, as in ExportFileUsingCallbacks.
 */
public abstract class AbstractCallbackExporter implements Exporter
{
    private final DocumentStylesSupplier documentStylesSupplier;

    protected AbstractCallbackExporter(DocumentStylesSupplier documentStylesSupplier)
    {
        this.documentStylesSupplier = documentStylesSupplier;
    }

    /* Render each word as styled runs, emitting a space between words even for empty runs. */
    private static void exportWords(Paragraph paragraph, Callbacks callbacks) throws IOException
    {
        if (paragraph
                .getWords()
                .size() == 1 && paragraph
                .getWords()
                .getFirst()
                .isEmpty())
        {
            callbacks.noText();
            return;
        }

        boolean raw = paragraph
                .getStyle()
                .equals("RAW");
        int previousStyle = 0;
        for (int index = 0;
                index < paragraph
                        .getWords()
                        .size();
                index++)
        {
            List<Word.StyledRun> runs = Word.parseWord(paragraph
                    .getWords()
                    .get(index), 0);
            boolean wordBreak = index > 0;
            if (runs.isEmpty())
                previousStyle = writeRun(callbacks, raw, previousStyle, wordBreak, 0, "");
            else
            {
                for (Word.StyledRun run : runs)
                {
                    previousStyle = writeRun(callbacks, raw, previousStyle, wordBreak, run.style(), run.text());
                    wordBreak = false;
                }
            }
        }
        endStyles(callbacks, previousStyle);
    }

    /* Underline is stopping, so close it before the space when the next word drops it. */
    private static int writeRun(Callbacks callbacks, boolean raw, int previousStyle,
            boolean wordBreak, int style, String text) throws IOException
    {
        if (wordBreak)
        {
            if ((previousStyle & Word.UNDERLINE) != 0 && (style & Word.UNDERLINE) == 0)
            {
                callbacks.styleEnd(Word.UNDERLINE);
                previousStyle &= ~Word.UNDERLINE;
            }
            writeText(callbacks, raw, " ");
        }

        /* Close the previous run in reverse nesting order, then open the new styles. */
        endStyles(callbacks, previousStyle);
        if ((style & Word.ITALIC) != 0)
            callbacks.styleStart(Word.ITALIC);
        if ((style & Word.BOLD) != 0)
            callbacks.styleStart(Word.BOLD);
        if ((style & Word.UNDERLINE) != 0)
            callbacks.styleStart(Word.UNDERLINE);
        writeText(callbacks, raw, text);
        return style;
    }

    /* Close inner tags before closing their enclosing tags. */
    private static void endStyles(Callbacks callbacks, int style) throws IOException
    {
        if ((style & Word.UNDERLINE) != 0)
            callbacks.styleEnd(Word.UNDERLINE);
        if ((style & Word.BOLD) != 0)
            callbacks.styleEnd(Word.BOLD);
        if ((style & Word.ITALIC) != 0)
            callbacks.styleEnd(Word.ITALIC);
    }

    /* RAW paragraphs pass their text through the format's raw-text callback. */
    private static void writeText(Callbacks callbacks, boolean raw, String text) throws IOException
    {
        if (raw)
            callbacks.rawText(text);
        else
            callbacks.text(text);
    }

    /**
     * Creates callbacks and any output state for a single export.
     */
    protected abstract Callbacks createCallbacks(Document document, Writer writer);

    @Override
    public final void exportDocument(Document document, Writer writer) throws IOException
    {
        /* List item numbers must be up to date before callbacks see the paragraphs. */
        Map<String, DocumentStyle> styles = documentStylesSupplier.get();
        document.renumber(styles);
        Callbacks callbacks = createCallbacks(document, writer);
        callbacks.prologue();

        /* Render the document by calling the appropriate functions on the callback table. */
        String listStyle = null;
        for (int index = 0; index < document.getParagraphs().size(); index++)
        {
            Paragraph paragraph = document.getParagraphs().get(index);
            boolean listItem = document
                    .styleAt(index, styles)
                    .list();
            if (listStyle != null && !listItem)
            {
                callbacks.listEnd(listStyle);
                listStyle = null;
            }
            if (listStyle == null && listItem)
            {
                listStyle = paragraph.getStyle();
                callbacks.listStart(listStyle);
            }

            callbacks.paragraphStart(paragraph);
            exportWords(paragraph, callbacks);
            callbacks.paragraphEnd(paragraph);
        }
        if (listStyle != null)
            callbacks.listEnd(listStyle);
        callbacks.epilogue();
    }

    /**
     * Hooks for the document structure, text and inline style changes.
     */
    protected interface Callbacks
    {
        default void prologue() throws IOException
        {
        }

        default void epilogue() throws IOException
        {
        }

        default void listStart(String style) throws IOException
        {
        }

        default void listEnd(String style) throws IOException
        {
        }

        default void paragraphStart(Paragraph paragraph) throws IOException
        {
        }

        default void paragraphEnd(Paragraph paragraph) throws IOException
        {
        }

        default void noText() throws IOException
        {
        }

        default void styleStart(int style) throws IOException
        {
        }

        default void styleEnd(int style) throws IOException
        {
        }

        void text(String text) throws IOException;

        default void rawText(String text) throws IOException
        {
            text(text);
        }
    }
}
