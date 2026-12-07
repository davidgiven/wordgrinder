package com.cowlark.wordgrinder.importer;

import com.cowlark.wordgrinder.document.Document;
import com.cowlark.wordgrinder.document.Paragraph;
import org.junit.Test;
import java.io.IOException;

import static org.assertj.core.api.Assertions.assertThat;

public final class TextImporterTest extends ImporterTestFixture
{
    /* Keep blank lines and decode plain text without treating control bytes as formatting. */
    @Test
    public void importsPlainParagraphs() throws IOException
    {
        Document document = new TextImporter().importDocument(utf8("one  two\r\n\r\n😀\u0018three\n"));
        assertThat(document.paragraphs)
                .extracting(Paragraph::style)
                .containsExactly("P", "P", "P");
        assertThat(document.paragraphs
                .get(0)
                .words()).containsExactly("one", "two");
        assertThat(document.paragraphs
                .get(1)
                .words()).containsExactly("");
        assertThat(document.paragraphs
                .get(2)
                .words()).containsExactly("😀three");
    }

    /* A final input line without a newline still contributes a paragraph. */
    @Test
    public void importsTheFinalLineWithoutATerminator() throws IOException
    {
        Document document = new TextImporter().importDocument(utf8("no trailing newline"));
        assertThat(document.paragraphs).hasSize(1);
        assertThat(document.paragraphs
                .getFirst()
                .words()).containsExactly("no", "trailing", "newline");
    }
}
