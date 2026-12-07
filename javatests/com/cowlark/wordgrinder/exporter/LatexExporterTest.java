package com.cowlark.wordgrinder.exporter;

import com.cowlark.wordgrinder.document.Document;
import com.cowlark.wordgrinder.document.Word;
import org.junit.Test;
import java.io.IOException;

import static org.assertj.core.api.Assertions.assertThat;

public final class LatexExporterTest extends ExporterTestFixture
{
    /* Verify typesetting commands, inline styles and reserved characters. */
    @Test
    public void exportsLatex() throws IOException
    {
        Document document = document(paragraph("H2", "a&b"), paragraph("LN", "one"), paragraph("LN", "two"),
                paragraph("P", Word.createStyleByte(Word.ITALIC) + "😀"), paragraph("PRE", "preformatted"));
        assertThat(export(LatexExporter.class, document))
                .contains("\\subsection{a\\&b}\n\\begin{enumerate}\n\\item{one}\n\\item{two}\n\\end{enumerate}\n",
                        "\\textit{😀}", "\\begin{verbatim}\npreformatted\n\\end{verbatim}\n")
                .endsWith("\\end{document}\n");
    }
}
