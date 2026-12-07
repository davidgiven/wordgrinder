package com.cowlark.wordgrinder.exporter;

import com.cowlark.wordgrinder.document.Document;
import com.cowlark.wordgrinder.document.DocumentStylesSupplier;
import com.cowlark.wordgrinder.document.Word;
import com.cowlark.wordgrinder.utils.Injector.Inject;
import java.io.IOException;
import java.io.Writer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Writes Markdown as in export/markdown.lua.
 */
public final class MarkdownExporter extends AbstractCallbackExporter
{
    /* Neutralise block markers so plain text round-trips through Markdown. */
    private static final Pattern ORDERED_MARKER = Pattern.compile("([0-9]+)([.)])");
    private static final Pattern BLOCK_MARKER = Pattern.compile("[-=]+|\\+");

    @Inject
    public MarkdownExporter(DocumentStylesSupplier styles)
    {
        super(styles);
    }

    /* Lua uses HTML tags for Markdown's inline styles. */
    private static String tag(int style)
    {
        return switch (style)
        {
            case Word.ITALIC -> "i";
            case Word.BOLD -> "b";
            case Word.UNDERLINE -> "u";
            default -> throw new IllegalArgumentException("Unsupported Markdown style: " + style);
        };
    }

    @Override
    protected Callbacks createCallbacks(Document document, Writer writer)
    {
        return new OutlineCallbacks(writer)
        {
            @Override
            protected String paragraphPrefix(String style)
            {
                return switch (style)
                {
                    case "H1" -> "# ";
                    case "H2" -> "## ";
                    case "H3" -> "### ";
                    case "H4" -> "#### ";
                    case "L", "LB" -> "- ";
                    case "LN" -> "1. ";
                    case "Q", "V" -> "> ";
                    case "RAW" -> "    ";
                    case "PRE" -> "`";
                    default -> "";
                };
            }

            @Override
            protected String paragraphSuffix(String style)
            {
                return switch (style)
                {
                    case "", "L", "LB", "LN", "RAW" -> "";
                    case "PRE" -> "`";
                    default -> "\n";
                };
            }

            @Override
            public void text(String text) throws IOException
            {
                Matcher ordered = ORDERED_MARKER.matcher(text);
                if (ordered.matches())
                    writer.write(ordered.group(1) + "\\" + ordered.group(2));
                else if (BLOCK_MARKER
                        .matcher(text)
                        .matches())
                    writer.write("\\" + text);
                else
                    writer.write(escape(text));
            }

            @Override
            public void styleStart(int style) throws IOException
            {
                writer.write("<" + tag(style) + ">");
            }

            @Override
            public void styleEnd(int style) throws IOException
            {
                writer.write("</" + tag(style) + ">");
            }
        };
    }
}
