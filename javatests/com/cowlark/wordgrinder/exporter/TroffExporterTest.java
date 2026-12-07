package com.cowlark.wordgrinder.exporter;

import com.cowlark.wordgrinder.document.Document;
import com.cowlark.wordgrinder.document.Word;
import org.junit.Test;
import java.io.IOException;

import static org.assertj.core.api.Assertions.assertThat;

public final class TroffExporterTest extends ExporterTestFixture
{
    /* Verify typesetting commands, inline styles and reserved characters. */
    @Test
    public void exportsTroff() throws IOException
    {
        Document document = document(paragraph("H2", "a&b"), paragraph("LN", "one"), paragraph("LN", "two"),
                paragraph("P", Word.createStyleByte(Word.ITALIC) + "😀"), paragraph("PRE", "preformatted"));
        assertThat(export(TroffExporter.class, document))
                .contains(".NH 2\na&b\n.IP 1. 3\none\n.IP 2. 3\ntwo\n",
                        "\\fI\\[u1F600]\\fR")
                .endsWith(".LD 1\npreformatted\n.DE\n");
    }
}
