package com.cowlark.wordgrinder.exporter;

import com.cowlark.wordgrinder.document.Document;
import com.cowlark.wordgrinder.document.Word;
import org.junit.Test;
import java.io.IOException;

import static org.assertj.core.api.Assertions.assertThat;

public final class OrgExporterTest extends ExporterTestFixture
{
    /* Check list grouping, inline markup and text escaping. */
    @Test
    public void exportsOrg() throws IOException
    {
        Document document = document(
                paragraph("H1", "heading"), paragraph("LB", "bullet"), paragraph("LN", "numbered"),
                paragraph("P", "---", "1.", "+", Word.createStyleByte(Word.BOLD) + "bold"),
                paragraph("PRE", "one"), paragraph("PRE", "two"));
        assertThat(export(OrgExporter.class, document))
                .isEqualTo("#+TITLE: sample\n\n* heading\n\n\n- bullet\n1. numbered\n\n"
                        + "--- 1. + *bold*\n\n#+begin_src\none\ntwo\n#+end_src\n\n");
    }
}
