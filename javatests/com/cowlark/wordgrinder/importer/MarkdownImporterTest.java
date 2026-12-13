package com.cowlark.wordgrinder.importer;

import com.cowlark.wordgrinder.document.Document;
import com.cowlark.wordgrinder.document.Paragraph;
import com.cowlark.wordgrinder.document.Word;
import org.junit.Test;
import java.io.IOException;

import static org.assertj.core.api.Assertions.assertThat;

public final class MarkdownImporterTest extends ImporterTestFixture
{
    /* Match the Lua paragraph styles and keep words ready for streamt serialisation. */
    @Test
    public void importsCommonMarkBlocksAndInlineStyles() throws IOException
    {
        Document document = new MarkdownImporter().importDocument(utf8("""
                ##### Heading
                
                **bold *both*** and <u>underline</u> with `code here` &amp; [link](https://example.com).
                
                > quote
                
                - bullet
                
                1. numbered
                
                ~~~
                two  spaces
                
                last
                ~~~
                
                <div>raw HTML</div>
                
                ---
                
                Final.
                """));
        assertThat(document.getParagraphs())
                .extracting(Paragraph::getStyle)
                .containsExactly("P", "H4", "P", "Q", "LB", "LN", "PRE", "PRE", "PRE", "RAW", "P", "P");
        assertThat(document.getParagraphs()
                .get(2)
                .getWords()).containsExactly(
                Word.createStyleByte(Word.BOLD) + "bold",
                Word.createStyleByte(Word.BOLD | Word.ITALIC) + "both",
                "and", Word.createStyleByte(Word.UNDERLINE) + "underline", "with",
                Word.createStyleByte(Word.UNDERLINE) + "code",
                Word.createStyleByte(Word.UNDERLINE) + "here", "&", "link.");
        assertThat(document.getParagraphs()
                .get(6)
                .getWords()).containsExactly("two", "", "spaces");
        assertThat(document.getParagraphs()
                .get(7)
                .getWords()).containsExactly("");
        assertThat(document.getParagraphs()
                .get(9)
                .toString()).isEqualTo("<div>raw HTML</div>");
    }
}
