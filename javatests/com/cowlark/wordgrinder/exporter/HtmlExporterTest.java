package com.cowlark.wordgrinder.exporter;

import com.cowlark.wordgrinder.BuildInfo;
import com.cowlark.wordgrinder.document.Document;
import com.cowlark.wordgrinder.document.DocumentStyle;
import com.cowlark.wordgrinder.document.DocumentStylesSupplier;
import com.cowlark.wordgrinder.document.Paragraph;
import com.cowlark.wordgrinder.document.Word;
import com.cowlark.wordgrinder.document.WordRenderer;
import com.cowlark.wordgrinder.eventbus.EventBus;
import com.cowlark.wordgrinder.nativeinterface.Screen;
import com.cowlark.wordgrinder.settings.HtmlExportDocumentSetSettings;
import com.cowlark.wordgrinder.utils.Injector;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import java.io.IOException;
import java.io.StringWriter;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

public final class HtmlExporterTest
{
    /* Build paragraphs directly so the test can include raw style controls. */
    private static Paragraph paragraph(String style, String... words)
    {
        return Paragraph
                .builder()
                .setDocumentStyle(style)
                .setWords(words)
                .build();
    }

    /* Export uses paragraph content without consulting rendering collaborators. */
    @Before
    public void bindParagraphDependencies()
    {
        Injector.resetForTesting();
        Injector.bindInstance(Screen.class, mock(Screen.class));
        Injector.bindInstance(WordRenderer.class, mock(WordRenderer.class));
        Injector.bindInstance(EventBus.class, new EventBus());
    }

    @After
    public void resetInjector()
    {
        Injector.resetForTesting();
    }

    /* Check the markup, list transitions and escaped text from the Lua exporter. */
    @Test
    public void exportsDocumentStructureAndInlineStyles() throws IOException
    {
        String underline = Word.createStyleByte(Word.UNDERLINE);
        String boldItalic = Word.createStyleByte(Word.BOLD | Word.ITALIC);
        Document document = Document.createDetached("<Title & text>");
        document.clearParagraphs();
        document.addParagraph(paragraph("H1", "A&B"));
        document.addParagraph(paragraph("P", underline + "first", "second", boldItalic + "<third>"));
        document.addParagraph(paragraph("LB", "bullet"));
        document.addParagraph(paragraph("L", "no", "bullet"));
        document.addParagraph(paragraph("LN", "numbered"));
        document.addParagraph(paragraph("LN", "again"));
        document.addParagraph(paragraph("PRE", "  one"));
        document.addParagraph(paragraph("PRE", ""));
        document.addParagraph(paragraph("PRE", "two"));
        document.addParagraph(paragraph("RAW", "<hr/>"));
        document.addParagraph(paragraph("P", ""));

        /* Use Lua's settings keys to replace one pair of inline tags. */
        Map<String, DocumentStyle> styles = Map.of(
                "LB",
                DocumentStyle
                        .builder("Bullet", "LB")
                        .setList(true)
                        .build(),
                "L",
                DocumentStyle
                        .builder("List", "L")
                        .setList(true)
                        .build(),
                "LN",
                DocumentStyle
                        .builder("Numbered", "LN")
                        .setList(true)
                        .setNumbered(true)
                        .build());
        HtmlExportDocumentSetSettings settings = new HtmlExportDocumentSetSettings();
        settings.boldOn = "<strong>";
        settings.boldOff = "</strong>";
        HtmlExporter exporter = new HtmlExporter(() -> styles, settings);
        StringWriter output = new StringWriter();
        exporter.exportDocument(document, output);
        assertThat(output.toString()).isEqualTo("""
                <html xmlns="http://www.w3.org/1999/xhtml"><head>
                <meta http-equiv="Content-Type" content="text/html;charset=utf-8"/>
                <meta name="generator" content="WordGrinder %s"/>
                <title>&lt;Title &amp; text&gt;</title>
                </head><body>
                
                <h1>A&amp;B</h1>
                <p><u>first</u> second <i><strong>&lt;third&gt;</strong></i></p>
                <ul>
                <li>bullet</li>
                <li style="list-style-type: none;">no bullet</li>
                <li style="list-style-type: decimal;" value=1>numbered</li>
                <li style="list-style-type: decimal;" value=2>again</li>
                </ul>
                <pre>  one
                
                two</pre>
                <hr/>
                <p><br/></p>
                </body>
                </html>
                """.formatted(BuildInfo.VERSION));
    }

    /* An injected exporter reads the registry at export time, including later replacements. */
    @Test
    public void usesTheCurrentInjectedStyleDefinitions() throws IOException
    {
        AtomicReference<Map<String, DocumentStyle>> styles = new AtomicReference<Map<String, DocumentStyle>>(Map.of());
        Injector.bindInstance(DocumentStylesSupplier.class, styles::get);
        HtmlExporter exporter = Injector.create(HtmlExporter.class);
        Document document = Document.createDetached("test");
        document.setParagraph(0, paragraph("LN", "first"));
        document.addParagraph(paragraph("LN", "second"));

        /* Install the numbered style after constructing the exporter. */
        styles.set(Map.of("LN",
                DocumentStyle
                        .builder("Numbered", "LN")
                        .setList(true)
                        .setNumbered(true)
                        .build()));
        StringWriter output = new StringWriter();
        exporter.exportDocument(document, output);
        assertThat(output.toString()).contains("value=1>first", "value=2>second");
    }
}
