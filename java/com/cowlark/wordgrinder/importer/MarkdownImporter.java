/* © 2020 David Given.
 * WordGrinder is licensed under the MIT open source licence. See COPYING.
 */
package com.cowlark.wordgrinder.importer;

import com.cowlark.wordgrinder.document.Word;
import org.commonmark.node.BlockQuote;
import org.commonmark.node.BulletList;
import org.commonmark.node.Code;
import org.commonmark.node.Emphasis;
import org.commonmark.node.FencedCodeBlock;
import org.commonmark.node.HardLineBreak;
import org.commonmark.node.Heading;
import org.commonmark.node.HtmlBlock;
import org.commonmark.node.HtmlInline;
import org.commonmark.node.IndentedCodeBlock;
import org.commonmark.node.Node;
import org.commonmark.node.OrderedList;
import org.commonmark.node.Paragraph;
import org.commonmark.node.SoftLineBreak;
import org.commonmark.node.StrongEmphasis;
import org.commonmark.node.Text;
import org.commonmark.node.ThematicBreak;
import org.commonmark.parser.Parser;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Locale;

import static java.lang.Math.min;

/**
 * Imports a CommonMark parse tree using the paragraph and character styles from markdown.lua.
 */
public final class MarkdownImporter extends AbstractImporter
{
    private static final Parser PARSER = Parser
            .builder()
            .build();

    /* Walk the parse tree, inheriting the enclosing list or quotation style. */
    private static void visitChildren(Node node, ImportState state, String style)
    {
        for (Node child = node.getFirstChild(); child != null; child = child.getNext())
            visit(child, state, style);
    }

    private static void visit(Node node, ImportState state, String style)
    {
        switch (node)
        {
            case BlockQuote quote -> visitChildren(quote, state, "Q");
            case BulletList list -> visitChildren(list, state, "LB");
            case OrderedList list -> visitChildren(list, state, "LN");
            case Paragraph paragraph ->
            {
                visitChildren(paragraph, state, style);
                state.flushParagraph(style);
            }
            case Heading heading ->
            {
                visitChildren(heading, state, style);
                state.flushParagraph("H" + min(4, heading.getLevel()));
            }
            case FencedCodeBlock block -> literal(state, block.getLiteral(), "PRE");
            case IndentedCodeBlock block -> literal(state, block.getLiteral(), "PRE");
            case HtmlBlock block -> literal(state, block.getLiteral(), "RAW");
            case ThematicBreak ignored -> blankParagraph(state);
            case Text text -> state.textWords(text.getLiteral(), false);
            case SoftLineBreak ignored -> state.flushWord(false);
            case HardLineBreak ignored ->
            { /* Lua ignores explicit line breaks. */ }
            case Code code ->
            {
                int previous = state.styles();
                state.styleOn(Word.UNDERLINE);
                state.textWords(code.getLiteral(), false);
                state.setStyles(previous);
            }
            case Emphasis emphasis -> styled(emphasis, state, style, Word.ITALIC);
            case StrongEmphasis strong -> styled(strong, state, style, Word.BOLD);
            case HtmlInline html -> inlineHtml(html.getLiteral(), state);
            default -> visitChildren(node, state, style);
        }
    }

    /* Keep nested emphasis active until its enclosing span ends. */
    private static void styled(Node node, ImportState state, String style, int attributes)
    {
        int previous = state.styles();
        state.styleOn(attributes);
        visitChildren(node, state, style);
        state.setStyles(previous);
    }

    /* Translate the inline HTML formatting accepted by the Lua importer. */
    private static void inlineHtml(String tag, ImportState state)
    {
        switch (tag.toLowerCase(Locale.ROOT))
        {
            case "<b>", "<strong>" -> state.styleOn(Word.BOLD);
            case "</b>", "</strong>" -> state.styleOff(Word.BOLD);
            case "<i>", "<em>" -> state.styleOn(Word.ITALIC);
            case "</i>", "</em>" -> state.styleOff(Word.ITALIC);
            case "<u>" -> state.styleOn(Word.UNDERLINE);
            case "</u>" -> state.styleOff(Word.UNDERLINE);
            default ->
            { /* Ignore other inline tags. */ }
        }
    }

    /* Keep interior blank lines and spaces in literal blocks. */
    private static void literal(ImportState state, String text, String style)
    {
        for (String line : text.split("\\r\\n|[\\n\\r]"))
        {
            state.textWords(line, true);
            state.flushParagraph(style);
        }
    }

    private static void blankParagraph(ImportState state)
    {
        state.flushParagraph("P");
        state.flushWord(true);
        state.flushParagraph("P");
    }

    @Override
    protected void read(InputStream input, ImportState state) throws IOException
    {
        /* Match the leading blank paragraph retained by Lua's Markdown importer. */
        Node markdown = PARSER.parseReader(new InputStreamReader(input, StandardCharsets.UTF_8));
        if (markdown.getFirstChild() != null)
            blankParagraph(state);
        visitChildren(markdown, state, "P");
        state.flushParagraph("P");
    }
}
