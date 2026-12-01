/* © 2008 David Given.
 * WordGrinder is licensed under the MIT open source licence. See COPYING.
 */
package com.cowlark.wordgrinder.importer;

import com.cowlark.wordgrinder.document.Document;
import com.cowlark.wordgrinder.document.Paragraph;
import com.cowlark.wordgrinder.document.Word;
import java.io.IOException;
import java.io.Reader;
import java.util.ArrayList;
import java.util.List;

/** Builds styled words and paragraphs as in Lua's CreateImporter. */
public abstract class AbstractImporter implements Importer
{
    @Override
    public final Document importDocument(Reader reader) throws IOException
    {
        /* Keep all parser state local to one import. */
        var document = new Document();
        read(reader, new ImportState(document));

        /* Remove the initial blank paragraph if anything was imported. */
        if (document.paragraphs.size() > 1)
            document.paragraphs.removeFirst();
        document.recountWords();
        return document;
    }

    protected abstract void read(Reader reader, ImportState state) throws IOException;

    /** Accumulates words with inline styles and commits them as paragraphs. */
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
                document.paragraphs.add(Paragraph.builder().setDocumentStyle(style).setWords(words).build());
                words.clear();
            }
        }
    }
}
