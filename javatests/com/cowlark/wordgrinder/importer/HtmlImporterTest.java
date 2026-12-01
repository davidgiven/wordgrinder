package com.cowlark.wordgrinder.importer;

import com.cowlark.wordgrinder.document.Paragraph;
import com.cowlark.wordgrinder.document.Word;
import com.cowlark.wordgrinder.eventbus.EventBus;
import com.cowlark.wordgrinder.nativeinterface.Screen;
import com.cowlark.wordgrinder.utils.Injector;
import java.io.IOException;
import java.io.StringReader;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

public final class HtmlImporterTest
{
    /* Construct paragraphs without a terminal. */
    @Before
    public void bindParagraphDependencies()
    {
        Injector.resetForTesting();
        Injector.bindInstance(Screen.class, mock(Screen.class));
        Injector.bindInstance(Word.class, mock(Word.class));
        Injector.bindInstance(EventBus.class, new EventBus());
    }

    @After
    public void resetInjector()
    {
        Injector.resetForTesting();
    }

    /* Import the structure, nested inline styles and entities used by the Lua importer. */
    @Test
    public void importsStyledHtmlBody() throws IOException
    {
        var document = new HtmlImporter().importDocument(new StringReader("""
                <!doctype html>
                <html><head><title>Ignored</title></head><BODY class="x > y">
                <p>four <b>bold<i>italic</i><u>underline</u></b> &amp; &#x1F600; &eacute;</p>
                <h1>heading</h1>
                <ul><li>bullet</li></ul><ol><li>number</li></ol>
                <!-- ignored --><pre>one  two
                three<br/>four</pre>
                </BODY></html>
                """));
        assertThat(document.paragraphs).extracting(Paragraph::style)
                .containsExactly("P", "H1", "LB", "LN", "PRE", "PRE", "PRE");
        var words = document.paragraphs.getFirst().words();
        assertThat(words).containsExactly("four",
                Word.createStyleByte(Word.BOLD) + "bold"
                        + Word.createStyleByte(Word.BOLD | Word.ITALIC) + "italic"
                        + Word.createStyleByte(Word.BOLD | Word.UNDERLINE) + "underline",
                "&", "😀", "é");
        assertThat(document.paragraphs.get(4).words()).containsExactly("one", "", "two");
        assertThat(document.paragraphs.get(5).words()).containsExactly("three");
        assertThat(document.paragraphs.get(6).words()).containsExactly("four");
    }

    /* A trailing literal ampersand is retained and style state resets between imports. */
    @Test
    public void keepsFinalTextAndResetsStateBetweenImports() throws IOException
    {
        var importer = new HtmlImporter();
        var first = importer.importDocument(new StringReader("<body><b>last &"));
        assertThat(first.paragraphs.getFirst().words()).containsExactly(Word.createStyleByte(Word.BOLD) + "last",
                Word.createStyleByte(Word.BOLD) + "&");
        var second = importer.importDocument(new StringReader("<body>plain"));
        assertThat(second.paragraphs.getFirst().words()).containsExactly("plain");
    }
}
