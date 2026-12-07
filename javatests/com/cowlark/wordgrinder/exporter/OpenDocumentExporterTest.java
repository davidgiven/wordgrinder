package com.cowlark.wordgrinder.exporter;

import com.cowlark.wordgrinder.document.Document;
import com.cowlark.wordgrinder.document.Word;
import com.cowlark.wordgrinder.utils.Injector;
import org.junit.Test;
import javax.xml.parsers.DocumentBuilderFactory;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;

import static org.assertj.core.api.Assertions.assertThat;

public final class OpenDocumentExporterTest extends ExporterTestFixture
{
    /* Check the stored mimetype and parse all XML parts in the complete ODT package. */
    @Test
    public void exportsOpenDocumentContentAndPackage() throws Exception
    {
        Document document = document(paragraph("H1", "heading"), paragraph("LN", "one", "<two>"),
                paragraph("P", Word.createStyleByte(Word.BOLD) + "bold"));
        String content = export(OpenDocumentExporter.class, document);
        assertThat(content).contains("<text:h text:style-name=\"H1\" text:outline-level=\"1\">heading</text:h>",
                "text:start-value=\"1\"",
                "one<text:s/>&lt;two&gt;",
                "<text:span text:style-name=\"B\">bold</text:span>");

        /* Verify archive layout and confirm the Writer and OutputStream APIs produce the same XML. */
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        Injector
                .create(OpenDocumentExporter.class)
                .exportDocument(document, output);
        LinkedHashMap<String, String> parts = new LinkedHashMap<String, String>();
        try (ZipInputStream input = new ZipInputStream(new ByteArrayInputStream(output.toByteArray())))
        {
            ZipEntry mimetype = input.getNextEntry();
            assertThat(mimetype.getName()).isEqualTo("mimetype");
            assertThat(mimetype.getMethod()).isEqualTo(ZipEntry.STORED);
            assertThat(new String(input.readAllBytes(), StandardCharsets.UTF_8))
                    .isEqualTo("application/vnd.oasis.opendocument.text");
            for (ZipEntry part = input.getNextEntry(); part != null; part = input.getNextEntry())
            {
                byte[] xml = input.readAllBytes();
                DocumentBuilderFactory
                        .newInstance()
                        .newDocumentBuilder()
                        .parse(new ByteArrayInputStream(xml));
                parts.put(part.getName(), new String(xml, StandardCharsets.UTF_8));
            }
        }
        assertThat(parts)
                .containsOnlyKeys("content.xml", "styles.xml", "settings.xml", "meta.xml", "META-INF/manifest.xml")
                .containsEntry("content.xml", content);
    }
}
