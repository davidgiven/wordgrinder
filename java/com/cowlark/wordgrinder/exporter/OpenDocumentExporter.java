/* © 2008 David Given.
 * WordGrinder is licensed under the MIT open source licence. See COPYING.
 */
package com.cowlark.wordgrinder.exporter;

import com.cowlark.wordgrinder.document.Document;
import com.cowlark.wordgrinder.document.DocumentStylesSupplier;
import com.cowlark.wordgrinder.document.Paragraph;
import com.cowlark.wordgrinder.document.Word;
import com.cowlark.wordgrinder.utils.Injector.Inject;
import java.io.FilterOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.io.StringWriter;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.util.zip.CRC32;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

/**
 * Writes OpenDocument content XML and complete .odt archives.
 */
public final class OpenDocumentExporter extends AbstractCallbackExporter
{
    private static final String MIME_TYPE = "application/vnd.oasis.opendocument.text";
    /* Package metadata and style declarations from export/opendocument.lua. */
    private static final String MANIFEST = """
            <?xml version="1.0" encoding="UTF-8"?>
            <manifest:manifest xmlns:manifest="urn:oasis:names:tc:opendocument:xmlns:manifest:1.0">
              <manifest:file-entry manifest:media-type="application/vnd.oasis.opendocument.text" manifest:full-path="/"/>
              <manifest:file-entry manifest:media-type="text/xml" manifest:full-path="content.xml"/>
              <manifest:file-entry manifest:media-type="text/xml" manifest:full-path="meta.xml"/>
              <manifest:file-entry manifest:media-type="text/xml" manifest:full-path="settings.xml"/>
              <manifest:file-entry manifest:media-type="text/xml" manifest:full-path="styles.xml"/>
            </manifest:manifest>
            """;
    private static final String STYLES = """
            <?xml version="1.0" encoding="UTF-8"?>
            <office:document-styles xmlns:text="urn:oasis:names:tc:opendocument:xmlns:text:1.0" xmlns:fo="urn:oasis:names:tc:opendocument:xmlns:xsl-fo-compatible:1.0" xmlns:style="urn:oasis:names:tc:opendocument:xmlns:style:1.0" xmlns:svg="urn:oasis:names:tc:opendocument:xmlns:svg-compatible:1.0" xmlns:office="urn:oasis:names:tc:opendocument:xmlns:office:1.0" office:version="1.0">
              <office:font-face-decls>
                <style:font-face style:name="monospace" svg:font-family="monospace" style:font-family-generic="modern" style:font-pitch="fixed"/>
                <style:font-face style:name="serif" svg:font-family="serif" style:font-family-generic="roman" style:font-pitch="variable"/>
              </office:font-face-decls>
              <office:styles>
                <style:style style:name="B" style:family="text">
                  <style:text-properties fo:font-weight="bold" style:font-weight-complex="bold" style:font-weight-asian="bold"/>
                </style:style>
                <style:style style:name="I" style:family="text">
                  <style:text-properties fo:font-style="italic" style:font-style-asian="italic" style:font-style-complex="italic"/>
                </style:style>
                <style:style style:name="UL" style:family="text">
                  <style:text-properties style:text-underline-style="solid" style:text-underline-width="auto" style:text-underline-color="font-color"/>
                </style:style>
                <style:style style:name="H1" style:family="paragraph" style:class="text">
                  <style:paragraph-properties fo:margin-top="5mm" fo:margin-bottom="2mm"/>
                  <style:text-properties fo:font-size="150%" style:font-name="serif" fo:font-weight="bold"/>
                </style:style>
                <style:style style:name="H2" style:family="paragraph" style:class="text">
                  <style:paragraph-properties fo:margin-top="5mm" fo:margin-bottom="2mm"/>
                  <style:text-properties fo:font-size="130%" style:font-name="serif" fo:font-weight="bold"/>
                </style:style>
                <style:style style:name="H3" style:family="paragraph" style:class="text">
                  <style:paragraph-properties fo:margin-top="5mm" fo:margin-bottom="2mm"/>
                  <style:text-properties fo:font-size="110%" style:font-name="serif" fo:font-weight="bold"/>
                </style:style>
                <style:style style:name="H4" style:family="paragraph" style:class="text">
                  <style:paragraph-properties fo:margin-top="5mm" fo:margin-bottom="2mm"/>
                  <style:text-properties style:font-name="serif" fo:font-weight="bold"/>
                </style:style>
                <style:style style:name="P" style:family="paragraph" style:class="text">
                  <style:paragraph-properties fo:margin-top="1.5mm" fo:margin-bottom="1.5mm"/>
                  <style:text-properties style:font-name="serif"/>
                </style:style>
                <style:style style:name="Q" style:family="paragraph" style:class="text">
                  <style:paragraph-properties fo:margin-top="1.5mm" fo:margin-bottom="1.5mm" fo:margin-left="10mm"/>
                  <style:text-properties style:font-name="serif"/>
                </style:style>
                <style:style style:name="V" style:family="paragraph" style:class="text">
                  <style:paragraph-properties fo:margin-left="10mm" fo:margin-top="0mm" fo:margin-bottom="0mm"/>
                  <style:text-properties style:font-name="serif"/>
                </style:style>
                <style:style style:name="PRE" style:family="paragraph" style:class="text">
                  <style:paragraph-properties fo:margin-top="0mm" fo:margin-bottom="0mm"/>
                  <style:text-properties style:font-name="monospace"/>
                </style:style>
                <text:list-style style:name="LB">
                  <text:list-level-style-bullet text:level="1" text:bullet-char="•">
                    <style:list-level-properties text:space-before="5mm" text:min-label-width="5mm"/>
                  </text:list-level-style-bullet>
                </text:list-style>
                <text:list-style style:name="LN">
                  <text:list-level-style-number text:level="1">
                    <style:list-level-properties text:space-before="5mm" text:min-label-width="5mm"/>
                  </text:list-level-style-number>
                </text:list-style>
                <text:list-style style:name="L">
                  <text:list-level-style-bullet text:level="1" text:bullet-char=" ">
                    <style:list-level-properties text:space-before="5mm" text:min-label-width="5mm"/>
                  </text:list-level-style-bullet>
                </text:list-style>
              </office:styles>
            </office:document-styles>
            """;
    private static final String SETTINGS = """
            <?xml version="1.0" encoding="UTF-8"?>
            <office:document-settings xmlns:office="urn:oasis:names:tc:opendocument:xmlns:office:1.0" office:version="1.0"/>
            """;
    private static final String META = """
            <?xml version="1.0" encoding="UTF-8"?>
            <office:document-meta xmlns:office="urn:oasis:names:tc:opendocument:xmlns:office:1.0" office:version="1.0"/>
            """;

    @Inject
    public OpenDocumentExporter(DocumentStylesSupplier styles)
    {
        super(styles);
    }

    /* Encode each XML part as UTF-8. */
    private static void writeEntry(ZipOutputStream zip, String name, String contents) throws IOException
    {
        zip.putNextEntry(new ZipEntry(name));
        zip.write(contents.getBytes(StandardCharsets.UTF_8));
        zip.closeEntry();
    }

    /**
     * Writes a complete ZIP package to the caller's stream, which remains open.
     */
    public void exportDocument(Document document, OutputStream output) throws IOException
    {
        /* Render content before starting the archive so export failures leave the stream untouched. */
        StringWriter content = new StringWriter();
        exportDocument(document, content);
        try (ZipOutputStream zip = new ZipOutputStream(new FilterOutputStream(output)
        {
            @Override
            public void write(byte[] data, int offset, int length) throws IOException
            {
                out.write(data, offset, length);
            }

            @Override
            public void close() throws IOException
            {
                flush();
            }
        }))
        {
            /* OpenDocument requires mimetype to be first and uncompressed. */
            byte[] mime = MIME_TYPE.getBytes(StandardCharsets.UTF_8);
            CRC32 crc = new CRC32();
            crc.update(mime);
            ZipEntry mimetype = new ZipEntry("mimetype");
            mimetype.setMethod(ZipEntry.STORED);
            mimetype.setSize(mime.length);
            mimetype.setCrc(crc.getValue());
            zip.putNextEntry(mimetype);
            zip.write(mime);
            zip.closeEntry();

            /* Include the same XML parts as the Lua package writer. */
            writeEntry(zip, "META-INF/manifest.xml", MANIFEST);
            writeEntry(zip, "styles.xml", STYLES);
            writeEntry(zip, "settings.xml", SETTINGS);
            writeEntry(zip, "meta.xml", META);
            writeEntry(zip, "content.xml", content.toString());
        }
    }

    @Override
    protected Callbacks createCallbacks(Document document, Writer writer)
    {
        return new Callbacks()
        {
            @Override
            public void prologue() throws IOException
            {
                writer.write("""
                        <?xml version="1.0" encoding="UTF-8"?>
                        <office:document-content office:version="1.0"
                        xmlns:office="urn:oasis:names:tc:opendocument:xmlns:office:1.0"
                        xmlns:text="urn:oasis:names:tc:opendocument:xmlns:text:1.0"
                        xmlns:fo="urn:oasis:names:tc:opendocument:xmlns:xsl-fo-compatible:1.0"
                        xmlns:style="urn:oasis:names:tc:opendocument:xmlns:style:1.0">
                        <office:body><office:text>
                        """);
            }

            @Override
            public void epilogue() throws IOException
            {
                writer.write("\n</office:text></office:body></office:document-content>\n");
            }

            @Override
            public void paragraphStart(Paragraph paragraph) throws IOException
            {
                writer.write('\n');
                String style = paragraph.getStyle();
                switch (style)
                {
                    case "H1", "H2", "H3", "H4" ->
                            writer.write("<text:h text:style-name=\"" + style + "\" text:outline-level=\"1\">");
                    case "L", "LB", "LN" ->
                    {
                        /* Only numbered list items have an explicit start value. */
                        String start = style.equals("LN") ? " text:start-value=\"" + paragraph.getNumber() + "\"" : "";
                        writer.write("<text:list text:style-name=\"" + style + "\"><text:list-item" + start
                                + "><text:p text:style-name=\"P\">");
                    }
                    case "RAW" ->
                    {
                    }
                    case "PRE", "Q", "V" -> writer.write("<text:p text:style-name=\"" + style + "\">");
                    default -> writer.write("<text:p text:style-name=\"P\">");
                }
            }

            @Override
            public void paragraphEnd(Paragraph paragraph) throws IOException
            {
                writer.write(switch (paragraph.getStyle())
                {
                    case "H1", "H2", "H3", "H4" -> "</text:h>";
                    case "L", "LB", "LN" -> "</text:p></text:list-item></text:list>";
                    case "RAW" -> "";
                    default -> "</text:p>";
                });
            }

            @Override
            public void text(String text) throws IOException
            {
                /* OpenDocument uses a separate element to preserve each space. */
                for (int i = 0; i < text.length(); i++)
                    switch (text.charAt(i))
                    {
                        case '&' -> writer.write("&amp;");
                        case '<' -> writer.write("&lt;");
                        case '>' -> writer.write("&gt;");
                        case ' ', '\t', '\r', '\n', '\f', 11 -> writer.write("<text:s/>");
                        default -> writer.write(text.charAt(i));
                    }
            }

            @Override
            public void rawText(String text) throws IOException
            {
                writer.write(text);
            }

            @Override
            public void styleStart(int style) throws IOException
            {
                writer.write("<text:span text:style-name=\"" + switch (style)
                {
                    case Word.ITALIC -> "I";
                    case Word.BOLD -> "B";
                    case Word.UNDERLINE -> "UL";
                    default -> throw new IllegalArgumentException("Unsupported OpenDocument style: " + style);
                } + "\">");
            }

            @Override
            public void styleEnd(int style) throws IOException
            {
                writer.write("</text:span>");
            }
        };
    }

}
