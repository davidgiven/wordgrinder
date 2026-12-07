package com.cowlark.wordgrinder.exporter;

import com.cowlark.wordgrinder.document.Document;
import com.cowlark.wordgrinder.document.Word;
import org.junit.Test;
import java.io.IOException;

import static org.assertj.core.api.Assertions.assertThat;

public final class TextExporterTest extends ExporterTestFixture
{
    /* Strip inline style markers and export headings as ordinary text. */
    @Test
    public void exportsTextWithoutStyleMarkers() throws IOException
    {
        Document document = document(
                paragraph("P", "one", "two", "three"),
                paragraph("P", "four", Word.createStyleByte(Word.BOLD) + "bold"
                        + Word.createStyleByte(Word.ITALIC) + "italic"
                        + Word.createStyleByte(Word.UNDERLINE) + "underline"),
                paragraph("H1", "heading"));
        assertThat(export(TextExporter.class, document))
                .isEqualTo("one two three\nfour bolditalicunderline\nheading\n");
    }
}
