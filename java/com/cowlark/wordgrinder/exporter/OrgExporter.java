package com.cowlark.wordgrinder.exporter;

import com.cowlark.wordgrinder.document.Document;
import com.cowlark.wordgrinder.document.DocumentStylesSupplier;
import com.cowlark.wordgrinder.document.Word;
import com.cowlark.wordgrinder.utils.Injector.Inject;
import java.io.IOException;
import java.io.Writer;

/**
 * Writes Org mode text as in export/org.lua.
 */
public final class OrgExporter extends AbstractCallbackExporter
{
    @Inject
    public OrgExporter(DocumentStylesSupplier styles)
    {
        super(styles);
    }

    @Override
    protected Callbacks createCallbacks(Document document, Writer writer)
    {
        return new OutlineCallbacks(writer)
        {
            @Override
            public void prologue() throws IOException
            {
                writer.write("#+TITLE: " + (document.getName() == null ? "" : document.getName()) + "\n");
            }

            @Override
            protected String paragraphPrefix(String style)
            {
                return switch (style)
                {
                    case "H1" -> "* ";
                    case "H2" -> "** ";
                    case "H3" -> "*** ";
                    case "H4" -> "**** ";
                    case "L", "LB" -> "- ";
                    case "LN" -> "1. ";
                    case "Q", "V" -> "#+begin_quote\n";
                    case "PRE" -> "#+begin_src\n";
                    default -> "";
                };
            }

            @Override
            protected String paragraphSuffix(String style)
            {
                return switch (style)
                {
                    case "", "L", "LB", "LN", "RAW" -> "";
                    case "Q", "V" -> "\n#+end_quote\n";
                    case "PRE" -> "\n#+end_src\n";
                    default -> "\n";
                };
            }

            @Override
            public void text(String text) throws IOException
            {
                writer.write(escape(text));
            }

            @Override
            public void styleStart(int style) throws IOException
            {
                writer.write(switch (style)
                {
                    case Word.ITALIC -> '/';
                    case Word.BOLD -> '*';
                    case Word.UNDERLINE -> '_';
                    default -> throw new IllegalArgumentException("Unsupported Org style: " + style);
                });
            }

            @Override
            public void styleEnd(int style) throws IOException
            {
                styleStart(style);
            }
        };
    }
}
