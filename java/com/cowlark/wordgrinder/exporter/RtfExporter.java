/* © 2011 David Given.
 * WordGrinder is licensed under the MIT open source licence. See COPYING.
 */
package com.cowlark.wordgrinder.exporter;

import com.cowlark.wordgrinder.document.Document;
import com.cowlark.wordgrinder.document.DocumentStylesSupplier;
import com.cowlark.wordgrinder.document.Paragraph;
import com.cowlark.wordgrinder.document.Word;
import com.cowlark.wordgrinder.utils.Injector.Inject;
import java.io.IOException;
import java.io.Writer;
import java.util.List;

/**
 * Writes the rich-text format from export/rtf.lua.
 */
public final class RtfExporter extends AbstractCallbackExporter
{
    /* Preserve the original stylesheet numbers and declarations. */
    private static final List<String> STYLES = List.of(
            "\\fs40\\sb400\\b\\sbasedon0 H1",
            "\\fs36\\sb360\\b\\sbasedon0 H2",
            "\\fs32\\sb320\\b\\sbasedon0 H3",
            "\\fs28\\sb280\\b\\sbasedon0 H4",
            "\\fs28\\sb140\\sbasedon0 P",
            "\\fs28\\sb140\\sbasedon5 L",
            "\\fs28\\sb140\\sbasedon5 LB",
            "\\fs28\\sb140\\li500\\sbasedon5 Q",
            "\\fs28\\sb140\\li500\\sbasedon5 V",
            "\\fs28\\sb140\\sbasedon5 PRE",
            "\\fs28\\sb140\\sbasedon5 LN");

    @Inject
    public RtfExporter(DocumentStylesSupplier styles)
    {
        super(styles);
    }

    private static String control(int style)
    {
        return switch (style)
        {
            case Word.ITALIC -> "\\i";
            case Word.BOLD -> "\\b";
            case Word.UNDERLINE -> "\\ul";
            default -> throw new IllegalArgumentException("Unsupported RTF style: " + style);
        };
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
                        {\\rtf1\\ansi\\deff0{\\fonttbl{\\f0 Times New Roman}}\\deflang1033\\widowctrl\\uc0{\\listtable
                        {\\list\\listtemplateid1\\listsimple
                        {\\listlevel\\levelnfc23{\\levelfollow1\\leveltext \\u8226;}\\fi-300\\li500}
                        \\listid1\\listname LB;}
                        }
                        {\\listoverridetable
                        {\\listoverride\\listid1\\listoverridecount0\\ls1}
                        }
                        {\\stylesheet
                        {\\s0 Normal;}
                        """);
                for (int index = 0; index < STYLES.size(); index++)
                    writer.write("{\\s" + (index + 1) + " " + STYLES.get(index) + ";}\n");
                writer.write("}\n\n");
            }

            @Override
            public void paragraphStart(Paragraph paragraph) throws IOException
            {
                /* Raw paragraphs supply their own RTF. Others use the stylesheet above. */
                String style = paragraph.getStyle();
                if (style.equals("RAW"))
                    return;
                int number = switch (style)
                {
                    case "H1" -> 1;
                    case "H2" -> 2;
                    case "H3" -> 3;
                    case "H4" -> 4;
                    case "L" -> 6;
                    case "LB" -> 7;
                    case "Q" -> 8;
                    case "V" -> 9;
                    case "PRE" -> 10;
                    case "LN" -> 11;
                    default -> 5;
                };
                writer.write("{\\pard\\s" + number);
                if (style.equals("LB"))
                    writer.write("\\ls1");
                writer.write(' ');
                if (style.equals("LN"))
                    writer.write(paragraph.getNumber() + ".\\tab ");
            }

            @Override
            public void paragraphEnd(Paragraph paragraph) throws IOException
            {
                writer.write(paragraph
                        .getStyle()
                        .equals("RAW") ? "\n" : "\\par}\n");
            }

            @Override
            public void epilogue() throws IOException
            {
                writer.write('}');
            }

            @Override
            public void text(String text) throws IOException
            {
                /* RTF uses signed UTF-16 units, including both halves of a surrogate pair. */
                for (int index = 0; index < text.length(); index++)
                {
                    char c = text.charAt(index);
                    if (c == '\\' || c == '{' || c == '}')
                        writer.write('\\');
                    if (c < 127)
                        writer.write(c);
                    else
                        writer.write("\\u" + (short) c + " ");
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
                writer.write("{" + control(style) + " ");
            }

            @Override
            public void styleEnd(int style) throws IOException
            {
                writer.write('}');
            }
        };
    }
}
