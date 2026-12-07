package com.cowlark.wordgrinder.exporter;

import com.cowlark.wordgrinder.document.Document;
import com.cowlark.wordgrinder.document.Word;
import org.junit.Test;
import java.io.IOException;

import static org.assertj.core.api.Assertions.assertThat;

public final class MarkdownExporterTest extends ExporterTestFixture
{
    /* Check list grouping, inline markup and text escaping. */
    @Test
    public void exportsMarkdown() throws IOException
    {
        Document document = document(
                paragraph("H1", "heading"), paragraph("LB", "bullet"), paragraph("LN", "numbered"),
                paragraph("P", "---", "1.", "+", Word.createStyleByte(Word.BOLD) + "bold"),
                paragraph("PRE", "one"), paragraph("PRE", "two"));
        assertThat(export(MarkdownExporter.class, document))
                .isEqualTo("\n# heading\n\n\n- bullet\n1. numbered\n\n\\--- 1\\. \\+ <b>bold</b>\n\n`one\ntwo`\n");
    }
}
