package com.cowlark.wordgrinder.exporter;

import com.cowlark.wordgrinder.document.Paragraph;
import java.io.IOException;
import java.io.Writer;

/**
 * Shared paragraph transitions for the Markdown and Org formats.
 */
abstract class OutlineCallbacks implements AbstractCallbackExporter.Callbacks
{
    protected final Writer writer;
    private String previousStyle = "";

    OutlineCallbacks(Writer writer)
    {
        this.writer = writer;
    }

    /* Both Lua exporters escape the same punctuation in ordinary text. */
    static String escape(String text)
    {
        StringBuilder escaped = new StringBuilder();
        for (int i = 0; i < text.length(); i++)
        {
            char c = text.charAt(i);
            if ("#<>`_*".indexOf(c) >= 0 || (c == '-' && i + 1 < text.length() && text.charAt(i + 1) == ' '))
                escaped.append('\\');
            escaped.append(c);
        }
        return escaped.toString();
    }

    protected abstract String paragraphPrefix(String style);

    protected abstract String paragraphSuffix(String style);

    @Override
    public final void paragraphStart(Paragraph paragraph) throws IOException
    {
        /* Merge consecutive preformatted paragraphs into one block. */
        String style = paragraph.getStyle();
        if (!style.equals("PRE") || !previousStyle.equals("PRE"))
        {
            writer.write(paragraphSuffix(previousStyle));
            writer.write('\n');
            writer.write(paragraphPrefix(style));
        }
        else
            writer.write('\n');
        previousStyle = style;
    }

    @Override
    public final void epilogue() throws IOException
    {
        writer.write(paragraphSuffix(previousStyle));
        writer.write('\n');
    }

    @Override
    public final void listStart(String style) throws IOException
    {
        writer.write('\n');
    }

    @Override
    public final void listEnd(String style) throws IOException
    {
        writer.write('\n');
    }

    @Override
    public final void rawText(String text) throws IOException
    {
        writer.write(text);
    }
}
