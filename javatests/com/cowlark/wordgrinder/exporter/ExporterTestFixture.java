package com.cowlark.wordgrinder.exporter;

import com.cowlark.wordgrinder.document.Document;
import com.cowlark.wordgrinder.document.DocumentStyle;
import com.cowlark.wordgrinder.document.DocumentStylesSupplier;
import com.cowlark.wordgrinder.document.Paragraph;
import com.cowlark.wordgrinder.document.Word;
import com.cowlark.wordgrinder.eventbus.EventBus;
import com.cowlark.wordgrinder.nativeinterface.Screen;
import com.cowlark.wordgrinder.utils.Injector;
import org.junit.After;
import org.junit.Before;
import java.io.IOException;
import java.io.StringWriter;
import java.util.List;
import java.util.Map;

import static org.mockito.Mockito.mock;

/**
 * Shared injector setup and document builders for the format tests.
 */
public abstract class ExporterTestFixture
{
    /* Export through the injected implementation and capture the character output. */
    protected static String export(Class<? extends Exporter> type, Document document) throws IOException
    {
        StringWriter output = new StringWriter();
        Injector
                .create(type)
                .exportDocument(document, output);
        return output.toString();
    }

    /* Use the same title and paragraph builder across the format fixtures. */
    protected static Document document(Paragraph... paragraphs)
    {
        Document document = Document.createDetached();
        document.setName("sample");
        document.paragraphs.clear();
        document.paragraphs.addAll(List.of(paragraphs));
        return document;
    }

    protected static Paragraph paragraph(String style, String... words)
    {
        return Paragraph
                .builder()
                .setDocumentStyle(style)
                .setWords(words)
                .build();
    }

    /* Bind the active style supplier and the paragraph's layout collaborators. */
    @Before
    public void setup()
    {
        Injector.resetForTesting();
        Injector.bindInstance(Screen.class, mock(Screen.class));
        Injector.bindInstance(Word.class, mock(Word.class));
        Injector.bindInstance(EventBus.class, new EventBus());
        DocumentStyle numbered = DocumentStyle
                .builder("Numbered", "LN")
                .setList(true)
                .setNumbered(true)
                .build();
        DocumentStyle bullet = DocumentStyle
                .builder("Bullet", "LB")
                .setList(true)
                .build();
        Injector.bindInstance(DocumentStylesSupplier.class, () -> Map.of("LN", numbered, "LB", bullet));
    }

    @After
    public void resetInjector()
    {
        Injector.resetForTesting();
    }
}
