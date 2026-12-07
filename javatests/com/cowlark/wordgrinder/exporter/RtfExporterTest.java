package com.cowlark.wordgrinder.exporter;

import com.cowlark.wordgrinder.document.Document;
import com.cowlark.wordgrinder.document.Word;
import org.junit.Test;
import java.io.IOException;

import static org.assertj.core.api.Assertions.assertThat;

public final class RtfExporterTest extends ExporterTestFixture
{
    /* RTF escapes literal syntax and represents supplementary characters as signed UTF-16 units. */
    @Test
    public void exportsRtf() throws IOException
    {
        Document document = document(paragraph("H1", "heading"), paragraph("LB", "bullet"),
                paragraph("P", Word.createStyleByte(Word.BOLD) + "{\\😀}"));
        assertThat(export(RtfExporter.class, document))
                .startsWith("{\\rtf1")
                .contains("{\\pard\\s1 heading\\par}", "{\\pard\\s7\\ls1 bullet\\par}",
                        "{\\pard\\s5 {\\b \\{\\\\\\u-10179 \\u-8704 \\}}\\par}")
                .endsWith("\n}");
    }
}
