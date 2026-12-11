/* © 2008 David Given.
 * WordGrinder is licensed under the MIT open source licence. See COPYING.
 */
package com.cowlark.wordgrinder.importer;

import com.cowlark.wordgrinder.document.Document;
import com.cowlark.wordgrinder.document.Paragraph;
import com.cowlark.wordgrinder.document.Word;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/**
 * Builds styled words and paragraphs as in Lua's CreateImporter.
 */
public abstract class AbstractImporter implements Importer
{
    @Override
    public final Document importDocument(InputStream input) throws IOException
    {
        /* Keep all parser state local to one import. */
        Document document = Document.createDetached("Imported document");
        read(input, new ImportState(document));

        /* Remove the initial blank paragraph if anything was imported. */
        if (document.paragraphs.size() > 1)
            document.paragraphs.removeFirst();
        document.recountWords();
        return document;
    }

    protected abstract void read(InputStream input, ImportState state) throws IOException;

    /**
     * Accumulates words with inline styles and commits them as paragraphs.
     */
    protected static final class ImportState
    {
        private final Document document;
        private final List<String> words = new ArrayList<>();
        private final StringBuilder word = new StringBuilder();
        private int attributes;
        private int wordAttributes;

        private ImportState(Document document)
        {
            this.document = document;
        }

        /* Apply style changes when the next text arrives. */
        public void styleOn(int style)
        {
            attributes |= style;
        }

        public void styleOff(int style)
        {
            attributes &= ~style;
        }

        public void text(String text)
        {
            if (text.isEmpty())
                return;
            if (wordAttributes != attributes)
            {
                word.append(Word.createStyleByte(attributes));
                wordAttributes = attributes;
            }
            word.append(text);
        }

        /* Split ordinary text into words while preserving spacing in literal blocks. */
        public void textWords(String text, boolean preserveSpaces)
        {
            int start = 0;
            for (int index = 0; index < text.length(); index++)
            {
                char c = text.charAt(index);
                if (c == ' ' || c == '\t' || c == '\n' || c == '\r' || c == '\f')
                {
                    text(text.substring(start, index));
                    flushWord(preserveSpaces);
                    start = index + 1;
                }
            }
            text(text.substring(start));
            if (preserveSpaces)
                flushWord(true);
        }

        /* Restore enclosing styles after a nested inline span. */
        public int styles()
        {
            return attributes;
        }

        public void setStyles(int styles)
        {
            attributes = styles;
        }

        /* Preformatted text can force empty words to preserve repeated spaces. */
        public void flushWord(boolean force)
        {
            if (!word.isEmpty() || force)
            {
                words.add(word.toString());
                word.setLength(0);
                wordAttributes = 0;
            }
        }

        /* A paragraph boundary also commits any outstanding word. */
        public void flushParagraph(String style)
        {
            flushWord(false);
            if (!words.isEmpty())
            {
                document.paragraphs.add(Paragraph
                        .builder()
                        .setDocumentStyle(style)
                        .setWords(words)
                        .build());
                words.clear();
            }
        }
    }
}
