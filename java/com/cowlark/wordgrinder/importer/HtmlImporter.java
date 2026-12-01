/* © 2008-2013 David Given.
 * WordGrinder is licensed under the MIT open source licence. See COPYING.
 */
package com.cowlark.wordgrinder.importer;

import com.cowlark.wordgrinder.document.Word;

import java.io.IOException;
import java.io.Reader;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Reads the HTML body into WordGrinder paragraphs, as in import/html.lua.
 */
public final class HtmlImporter extends AbstractImporter
{
    /* Read tags with quoted attributes intact, alongside entities, whitespace and text. */
    private static final Pattern TOKENS = Pattern.compile(
            "<!--[\\s\\S]*?(?:-->|\\z)|<\\s*(/?)\\s*([a-zA-Z][a-zA-Z0-9:-]*)(?:\"[^\"]*\"|'[^']*'|[^<>\"']++)*+>"
                    + "|<![^>]*>|&(?:#[xX][0-9a-fA-F]+|#[0-9]+|[a-zA-Z][a-zA-Z0-9]*);"
                    + "|\\r\\n?|[ \\t\\n\\f]|[^<& \\t\\r\\n\\f]+|[<&]");

    private static final Pattern CONTROLS = Pattern.compile("[\\x00-\\x1f\\x7f]");

    @Override
    protected void read(Reader reader, ImportState state) throws IOException
    {
        /* Character decoding belongs to the caller. Collapse whitespace as tokens are consumed. */
        var data = new StringBuilder();
        char[] buffer = new char[4096];
        int length;
        while ((length = reader.read(buffer)) != -1)
            data.append(buffer, 0, length);
        var tokens = TOKENS.matcher(data.toString());
        boolean inBody = false;
        boolean preformatted = false;
        String style = "P";
        String listStyle = "LB";

        /* Skip tokens until we hit a body tag. */
        while (tokens.find())
        {
            String tag = tokens.group(2);
            if (tag != null)
                tag = tokens.group(1) + tag.toLowerCase(Locale.ROOT);
            if (!inBody)
            {
                inBody = "body".equals(tag);
                continue;
            }

            /* Recognise the structural and inline elements supported by the Lua importer. */
            if (tag != null)
            {
                if (tag.equals("/body"))
                    break;
                switch (tag)
                {
                    case "p", "/p", "br", "/h1", "/h2", "/h3", "/h4", "/pre" ->
                    {
                        state.flushParagraph(style);
                        if (tag.equals("/pre"))
                            preformatted = false;
                        style = preformatted ? "PRE" : "P";
                    }
                    case "h1", "h2", "h3", "h4", "li", "pre" ->
                    {
                        state.flushParagraph(style);
                        style = switch (tag)
                        {
                            case "li" -> listStyle;
                            case "pre" -> "PRE";
                            default -> tag.toUpperCase(Locale.ROOT);
                        };
                        preformatted = tag.equals("pre");
                    }
                    case "ol" -> listStyle = "LN";
                    case "ul" -> listStyle = "LB";
                    case "i", "em" -> state.styleOn(Word.ITALIC);
                    case "/i", "/em" -> state.styleOff(Word.ITALIC);
                    case "b", "strong" -> state.styleOn(Word.BOLD);
                    case "/b", "/strong" -> state.styleOff(Word.BOLD);
                    case "u" -> state.styleOn(Word.UNDERLINE);
                    case "/u" -> state.styleOff(Word.UNDERLINE);
                    default ->
                    { /* Ignore unrecognised elements. */ }
                }
                continue;
            }

            /* Line breaks in preformatted blocks end a paragraph. Other whitespace ends a word. */
            String token = tokens.group();
            switch (token)
            {
                case "\r", "\r\n", "\n" ->
                {
                    if (preformatted)
                        state.flushParagraph("PRE");
                    else
                        state.flushWord(false);
                }
                case " ", "\t", "\f" -> state.flushWord(preformatted);
                default ->
                {
                    if (token.startsWith("&") && token.endsWith(";"))
                        state.text(HtmlEntities.decode(token));
                    else if (!token.startsWith("<!"))
                        state.text(CONTROLS
                                .matcher(token)
                                .replaceAll(""));
                }
            }
        }
        state.flushParagraph(style);
    }
}
