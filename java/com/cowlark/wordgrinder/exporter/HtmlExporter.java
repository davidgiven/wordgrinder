/* © 2008 David Given.
 * WordGrinder is licensed under the MIT open source licence. See COPYING.
 */
package com.cowlark.wordgrinder.exporter;

import com.cowlark.wordgrinder.BuildInfo;
import com.cowlark.wordgrinder.document.Document;
import com.cowlark.wordgrinder.document.DocumentStylesSupplier;
import com.cowlark.wordgrinder.document.Paragraph;
import com.cowlark.wordgrinder.document.Word;
import com.cowlark.wordgrinder.utils.Injector.Inject;
import java.io.IOException;
import java.io.Writer;
import java.util.Map;
import org.jspecify.annotations.Nullable;

/** Writes HTML using the paragraph and inline markup from export/html.lua. */
public final class HtmlExporter extends AbstractCallbackExporter
{
    /* Share the Lua setting keys and defaults with the configuration dialogue. */
    public enum Tag
    {
        UNDERLINE_ON("underline_on", "<u>"),
        UNDERLINE_OFF("underline_off", "</u>"),
        ITALIC_ON("italic_on", "<i>"),
        ITALIC_OFF("italic_off", "</i>"),
        BOLD_ON("bold_on", "<b>"),
        BOLD_OFF("bold_off", "</b>");

        private final String key;
        private final String fallback;

        Tag(String key, String fallback)
        {
            this.key = key;
            this.fallback = fallback;
        }

        public String key()
        {
            return key;
        }

        public String value(Map<?, ?> settings)
        {
            Object configured = settings.get(key);
            return configured instanceof String text ? text : fallback;
        }
    }

    private final Map<?, ?> settings;

    /** Uses the editor's style definitions and Lua's default inline tags. */
    @Inject
    public HtmlExporter(DocumentStylesSupplier documentStylesSupplier)
    {
        this(documentStylesSupplier, Map.of());
    }

    /** Accepts the Lua htmlexport settings, with defaults for omitted tags. */
    public HtmlExporter(DocumentStylesSupplier documentStylesSupplier, Map<?, ?> settings)
    {
        super(documentStylesSupplier);
        this.settings = settings;
    }

    @Override
    protected Callbacks createCallbacks(Document document, Writer writer)
    {
        return new HtmlCallbacks(document, writer);
    }

    /* Escape text and titles, leaving raw paragraphs and configured tags alone. */
    private static String escape(String text)
    {
        return text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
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
            writer.write("<title>" + escape(document.name == null ? "" : document.name) + "</title>\n");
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
            Tag tag = switch (style)
            {
                case Word.ITALIC -> opening ? Tag.ITALIC_ON : Tag.ITALIC_OFF;
                case Word.BOLD -> opening ? Tag.BOLD_ON : Tag.BOLD_OFF;
                case Word.UNDERLINE -> opening ? Tag.UNDERLINE_ON : Tag.UNDERLINE_OFF;
                default -> throw new IllegalArgumentException("Unsupported HTML export style: " + style);
            };
            writer.write(tag.value(settings));
        }
    }
}
