package com.cowlark.wordgrinder.app;

import com.cowlark.wordgrinder.document.Document;
import com.cowlark.wordgrinder.document.Paragraph;
import com.cowlark.wordgrinder.document.Word;
import com.cowlark.wordgrinder.exporter.AbstractCallbackExporter;
import org.junit.Test;
import java.io.StringWriter;
import java.io.Writer;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

public class WeirdnessStrayControlCharInExportTest extends WordProcessorTestSupport
{
    @Test
    public void dropsAStandaloneStyleMarkerFromExport() throws Exception
    {
        /* Test the low-level function that's actually got the bug in it. */
        String control = Word.createStyleByte(0);
        assertThat(Word.parseWord(control, 0)).isEmpty();

        /* And now do an end-to-end test of the exporter framework which was provoking it. */
        Fixture fixture = new Fixture();
        Document document = fixture.processor.getCurrentDocument();
        document.paragraphs.set(0, fixture.paragraph("one"));

        /* This can actually happen by the right sequence of user operations,
         * but it's a bit brittle and I want to be absolutely sure it happens
         * for the test case.
         */
        document.paragraphs.add(fixture.paragraph(control));
        document.paragraphs.add(fixture.paragraph("two"));

        List<String> events = new ArrayList<>();
        AbstractCallbackExporter exporter = new AbstractCallbackExporter(fixture.processor::getDocumentStyles)
        {
            @Override
            protected Callbacks createCallbacks(Document document, Writer writer)
            {
                return new Callbacks()
                {
                    @Override
                    public void prologue()
                    {
                        events.add("prologue");
                    }

                    @Override
                    public void paragraphStart(Paragraph paragraph)
                    {
                        events.add("start " + paragraph.style());
                    }

                    @Override
                    public void text(String text)
                    {
                        events.add("text " + text);
                    }

                    @Override
                    public void paragraphEnd(Paragraph paragraph)
                    {
                        events.add("end " + paragraph.style());
                    }

                    @Override
                    public void epilogue()
                    {
                        events.add("epilogue");
                    }
                };
            }
        };
        exporter.exportDocument(document, new StringWriter());

        assertThat(events).containsExactly("prologue",
                "start P", "text one", "end P",
                "start P", "text ", "end P",
                "start P", "text two", "end P", "epilogue");
    }
}
