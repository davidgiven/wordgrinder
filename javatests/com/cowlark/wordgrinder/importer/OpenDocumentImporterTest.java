package com.cowlark.wordgrinder.importer;

import com.cowlark.wordgrinder.document.Document;
import com.cowlark.wordgrinder.document.Paragraph;
import com.cowlark.wordgrinder.document.Word;
import org.junit.Test;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

public final class OpenDocumentImporterTest extends ImporterTestFixture
{
    /* Create a UTF-8 XML part for the archive fixture. */
    private static void part(ZipOutputStream zip, String name, String contents) throws IOException
    {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(contents.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }

    /* Resolve named and automatic styles across both parts of the ZIP. */
    @Test
    public void importsZipWithInheritedStylesAndListItems() throws IOException
    {
        ByteArrayOutputStream archive = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(archive))
        {
            part(zip, "content.xml", """
                    <o:document-content xmlns:o="urn:oasis:names:tc:opendocument:xmlns:office:1.0"
                         xmlns:s="urn:oasis:names:tc:opendocument:xmlns:style:1.0"
                         xmlns:t="urn:oasis:names:tc:opendocument:xmlns:text:1.0"
                         xmlns:f="urn:oasis:names:tc:opendocument:xmlns:xsl-fo-compatible:1.0">
                      <o:automatic-styles><s:style s:name="B" s:parent-style-name="I">
                        <s:text-properties f:font-weight="bold"/>
                      </s:style></o:automatic-styles>
                      <o:body><o:text>
                        <t:h t:outline-level="5">heading</t:h>
                        <t:p t:style-name="Quote"><t:span t:style-name="B">bold</t:span><t:s/>plain &amp; 😀</t:p>
                        <t:list><t:list-item t:start-value="1"><t:p>number</t:p></t:list-item></t:list>
                      </o:text></o:body>
                    </o:document-content>
                    """);
            part(zip, "styles.xml", """
                    <o:document-styles xmlns:o="urn:oasis:names:tc:opendocument:xmlns:office:1.0"
                         xmlns:s="urn:oasis:names:tc:opendocument:xmlns:style:1.0"
                         xmlns:f="urn:oasis:names:tc:opendocument:xmlns:xsl-fo-compatible:1.0">
                      <o:styles>
                        <s:style s:name="I"><s:text-properties f:font-style="italic"/></s:style>
                        <s:style s:name="Quote"><s:paragraph-properties f:margin-left="1cm"/></s:style>
                      </o:styles>
                    </o:document-styles>
                    """);
        }
        Importer importer = new OpenDocumentImporter();
        Document document = importer.importDocument(new ByteArrayInputStream(archive.toByteArray()));
        assertThat(document.getParagraphs())
                .extracting(Paragraph::getStyle)
                .containsExactly("H4", "Q", "LN");
        assertThat(document.getParagraphs()
                .get(1)
                .getWords()).containsExactly(
                Word.createStyleByte(Word.ITALIC | Word.BOLD) + "bold", "plain", "&", "😀");
    }

    /* Read the original OpenDocument regression fixture with mixed inline styles and lists. */
    @Test
    public void importsTheHistoricalOpenDocumentFixture() throws IOException
    {
        try (InputStream input = getClass().getResourceAsStream("/testdoc.odt"))
        {
            assertThat(input).isNotNull();
            Document document = new OpenDocumentImporter().importDocument(input);
            assertThat(document.getParagraphs())
                    .extracting(Paragraph::getStyle)
                    .contains("H1", "LB", "LN", "P");
            assertThat(document.getParagraphs()
                    .getFirst()
                    .getWords()).containsExactly("Heading", "1");
            assertThat(document.getParagraphs()
                    .get(1)
                    .getWords()).anySatisfy(word -> {
                assertThat(Word.getWordText(word)).isEqualTo("bolditalicunderline");
                assertThat(Word.getStyleFromWord(word, 1)).isEqualTo(Word.BOLD | Word.ITALIC | Word.UNDERLINE);
            });
        }
    }

    /* Reject document type declarations inside an ODT package. */
    @Test
    public void rejectsDocumentTypeDeclarations() throws IOException
    {
        ByteArrayOutputStream archive = new ByteArrayOutputStream();
        try (ZipOutputStream zip = new ZipOutputStream(archive))
        {
            part(zip, "styles.xml", "<styles/>");
            part(zip, "content.xml", "<!DOCTYPE doc><doc/>");
        }
        assertThatExceptionOfType(IOException.class)
                .isThrownBy(() ->
                        new OpenDocumentImporter().importDocument(new ByteArrayInputStream(archive.toByteArray())))
                .withMessageContaining("DTD");
    }
}
