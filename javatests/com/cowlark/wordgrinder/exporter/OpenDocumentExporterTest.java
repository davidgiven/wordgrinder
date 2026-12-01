package com.cowlark.wordgrinder.exporter;

import com.cowlark.wordgrinder.document.Word;
import com.cowlark.wordgrinder.utils.Injector;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.zip.ZipEntry;
import java.util.zip.ZipInputStream;
import javax.xml.parsers.DocumentBuilderFactory;
import org.junit.Test;

import static org.assertj.core.api.Assertions.assertThat;

public final class OpenDocumentExporterTest extends ExporterTestFixture
{
    /* Check the stored mimetype and parse all XML parts in the complete ODT package. */
    @Test
    public void exportsOpenDocumentContentAndPackage() throws Exception
    {
        var document = document(paragraph("H1", "heading"), paragraph("LN", "one", "<two>"),
                paragraph("P", Word.createStyleByte(Word.BOLD) + "bold"));
        var content = export(OpenDocumentExporter.class, document);
        assertThat(content).contains("<text:h text:style-name=\"H1\" text:outline-level=\"1\">heading</text:h>",
                "text:start-value=\"1\"",
                "one<text:s/>&lt;two&gt;",
                "<text:span text:style-name=\"B\">bold</text:span>");

        /* Verify archive layout and confirm the Writer and OutputStream APIs produce the same XML. */
        var output = new ByteArrayOutputStream();
        Injector
                .create(OpenDocumentExporter.class)
                .exportDocument(document, output);
        var parts = new LinkedHashMap<String, String>();
        try (var input = new ZipInputStream(new ByteArrayInputStream(output.toByteArray())))
        {
            var mimetype = input.getNextEntry();
            assertThat(mimetype.getName()).isEqualTo("mimetype");
            assertThat(mimetype.getMethod()).isEqualTo(ZipEntry.STORED);
            assertThat(new String(input.readAllBytes(), StandardCharsets.UTF_8))
                    .isEqualTo("application/vnd.oasis.opendocument.text");
            for (var part = input.getNextEntry(); part != null; part = input.getNextEntry())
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
