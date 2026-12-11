/* © 2008 David Given.
 * WordGrinder is licensed under the MIT open source licence. See COPYING.
 */
package com.cowlark.wordgrinder.exporter;

import com.cowlark.wordgrinder.BuildInfo;
import com.cowlark.wordgrinder.document.Document;
import com.cowlark.wordgrinder.document.DocumentStylesSupplier;
import com.cowlark.wordgrinder.document.Paragraph;
import com.cowlark.wordgrinder.document.Word;
import com.cowlark.wordgrinder.settings.HtmlExportDocumentSetSettings;
import com.cowlark.wordgrinder.utils.Injector.Inject;
import org.jspecify.annotations.Nullable;
import java.io.IOException;
import java.io.Writer;

/**
 * Writes HTML using the paragraph and inline markup from export/html.lua.
 */
public final class HtmlExporter extends AbstractCallbackExporter
{
    /* Read inline tags from the active document set. */
    private final HtmlExportDocumentSetSettings settings;

    /**
     * Uses the editor's style definitions and Lua's default inline tags.
     */
    @Inject
    public HtmlExporter(DocumentStylesSupplier documentStylesSupplier)
    {
        this(documentStylesSupplier, new HtmlExportDocumentSetSettings());
    }

    /**
     * Accepts the Lua htmlexport settings, with defaults for omitted tags.
     */
    public HtmlExporter(DocumentStylesSupplier documentStylesSupplier, HtmlExportDocumentSetSettings settings)
    {
        super(documentStylesSupplier);
        this.settings = settings;
    }

    /* Escape text and titles, leaving raw paragraphs and configured tags alone. */
    private static String escape(String text)
    {
        return text
                .replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;");
    }

    /* Map the WordGrinder paragraph styles to their HTML elements. */
    private static String element(String style)
    {
        return switch (style)
        {
            case "H1" -> "h1";
            case "H2" -> "h2";
            case "H3" -> "h3";
            case "H4" -> "h4";
            case "Q", "V" -> "blockquote";
            case "PRE" -> "pre";
            case "L", "LB", "LN" -> "li";
            case "RAW" -> "";
            default -> "p";
        };
    }

    @Override
    protected Callbacks createCallbacks(Document document, Writer writer)
    {
        return new HtmlCallbacks(document, writer);
    }

    /* Keep the current paragraph and list open until the next paragraph is known. */
    private final class HtmlCallbacks implements Callbacks
    {
        private final Document document;
        private final Writer writer;
        private @Nullable String previousElement;

        HtmlCallbacks(Document document, Writer writer)
        {
            this.document = document;
            this.writer = writer;
        }

        @Override
        public void prologue() throws IOException
        {
            writer.write("<html xmlns=\"http://www.w3.org/1999/xhtml\"><head>\n");
            writer.write("<meta http-equiv=\"Content-Type\" content=\"text/html;charset=utf-8\"/>\n");
            writer.write("<meta name=\"generator\" content=\"WordGrinder " + escape(BuildInfo.VERSION) + "\"/>\n");
            writer.write("<title>" + escape(document.getName() == null ? "" : document.getName()) + "</title>\n");
            writer.write("</head><body>\n");
        }

        @Override
        public void paragraphStart(Paragraph paragraph) throws IOException
        {
            /* Consecutive preformatted paragraphs share a single pre element. */
            String next = element(paragraph.style());
            if ("pre".equals(previousElement) && next.equals("pre"))
            {
                writer.write('\n');
                return;
            }
            endParagraph(next);

            /* The three list styles share a list and differ only in their item markup. */
            if (next.equals("li") && !"li".equals(previousElement))
                writer.write("<ul>\n");
            switch (paragraph.style())
            {
                case "L" -> writer.write("<li style=\"list-style-type: none;\">");
                case "LN" -> writer.write("<li style=\"list-style-type: decimal;\" value=" + paragraph.number + ">");
                default ->
                {
                    if (!next.isEmpty())
                        writer.write("<" + next + ">");
                }
            }
            previousElement = next;
        }

        /* End the preceding paragraph and close its list when the next style leaves it. */
        private void endParagraph(String next) throws IOException
        {
            if (previousElement != null && !previousElement.isEmpty())
                writer.write("</" + previousElement + ">");
            writer.write('\n');
            if ("li".equals(previousElement) && !next.equals("li"))
                writer.write("</ul>\n");
        }

        @Override
        public void epilogue() throws IOException
        {
            endParagraph("");
            writer.write("</body>\n</html>\n");
        }

        @Override
        public void text(String text) throws IOException
        {
            writer.write(escape(text));
        }

        @Override
        public void rawText(String text) throws IOException
        {
            writer.write(text);
        }

        @Override
        public void noText() throws IOException
        {
            if (!"pre".equals(previousElement))
                writer.write("<br/>");
        }

        @Override
        public void styleStart(int style) throws IOException
        {
            writeStyle(style, true);
        }

        @Override
        public void styleEnd(int style) throws IOException
        {
            writeStyle(style, false);
        }

        /* Read the same six tag overrides as the Lua HTML exporter. */
        private void writeStyle(int style, boolean opening) throws IOException
        {
            String tag = switch (style)
            {
                case Word.ITALIC -> opening ? settings.italicOn : settings.italicOff;
                case Word.BOLD -> opening ? settings.boldOn : settings.boldOff;
                case Word.UNDERLINE -> opening ? settings.underlineOn : settings.underlineOff;
                default -> throw new IllegalArgumentException("Unsupported HTML export style: " + style);
            };
            writer.write(tag);
        }
    }
}
