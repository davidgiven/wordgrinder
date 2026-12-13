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
        assertThat(document.getParagraphs())
                .extracting(Paragraph::getStyle)
                .containsExactly("P", "P", "P");
        assertThat(document.getParagraphs()
                .get(0)
                .getWords()).containsExactly("one", "two");
        assertThat(document.getParagraphs()
                .get(1)
                .getWords()).containsExactly("");
        assertThat(document.getParagraphs()
                .get(2)
                .getWords()).containsExactly("😀three");
    }

    /* A final input line without a newline still contributes a paragraph. */
    @Test
    public void importsTheFinalLineWithoutATerminator() throws IOException
    {
        Document document = new TextImporter().importDocument(utf8("no trailing newline"));
        assertThat(document.getParagraphs()).hasSize(1);
        assertThat(document.getParagraphs()
                .getFirst()
                .getWords()).containsExactly("no", "trailing", "newline");
    }
}
