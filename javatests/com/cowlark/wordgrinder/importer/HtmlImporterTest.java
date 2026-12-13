package com.cowlark.wordgrinder.importer;

import com.cowlark.wordgrinder.document.Document;
import com.cowlark.wordgrinder.document.Paragraph;
import com.cowlark.wordgrinder.document.Word;
import com.google.common.collect.ImmutableList;
import org.junit.Test;
import java.io.IOException;

import static org.assertj.core.api.Assertions.assertThat;

public final class HtmlImporterTest extends ImporterTestFixture
{
    /* Import the structure, nested inline styles and entities used by the Lua importer. */
    @Test
    public void importsStyledHtmlBody() throws IOException
    {
        Document document = new HtmlImporter().importDocument(utf8("""
                <!doctype html>
                <html><head><title>Ignored</title></head><BODY class="x > y">
                <p>four <b>bold<i>italic</i><u>underline</u></b> &amp; &#x1F600; &eacute;</p>
                <h1>heading</h1>
                <ul><li>bullet</li></ul><ol><li>number</li></ol>
                <!-- ignored --><pre>one  two
                three<br/>four</pre>
                </BODY></html>
                """));
        assertThat(document.getParagraphs())
                .extracting(Paragraph::getStyle)
                .containsExactly("P", "H1", "LB", "LN", "PRE", "PRE", "PRE");
        ImmutableList<String> words = document.getParagraphs()
                .getFirst()
                .getWords();
        assertThat(words).containsExactly("four",
                Word.createStyleByte(Word.BOLD) + "bold"
                        + Word.createStyleByte(Word.BOLD | Word.ITALIC) + "italic"
                        + Word.createStyleByte(Word.BOLD | Word.UNDERLINE) + "underline",
                "&", "😀", "é");
        assertThat(document.getParagraphs()
                .get(4)
                .getWords()).containsExactly("one", "", "two");
        assertThat(document.getParagraphs()
                .get(5)
                .getWords()).containsExactly("three");
        assertThat(document.getParagraphs()
                .get(6)
                .getWords()).containsExactly("four");
    }

    /* A trailing literal ampersand is retained and style state resets between imports. */
    @Test
    public void keepsFinalTextAndResetsStateBetweenImports() throws IOException
    {
        HtmlImporter importer = new HtmlImporter();
        Document first = importer.importDocument(utf8("<body><b>last &"));
        assertThat(first.getParagraphs()
                .getFirst()
                .getWords()).containsExactly(Word.createStyleByte(Word.BOLD) + "last",
                Word.createStyleByte(Word.BOLD) + "&");
        Document second = importer.importDocument(utf8("<body>plain"));
        assertThat(second.getParagraphs()
                .getFirst()
                .getWords()).containsExactly("plain");
    }
}
