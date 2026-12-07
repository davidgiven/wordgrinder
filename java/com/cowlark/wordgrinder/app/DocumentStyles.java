package com.cowlark.wordgrinder.app;

import com.cowlark.wordgrinder.document.DocumentStyle;
import com.google.common.collect.ImmutableMap;
import java.util.List;

/**
 * Builds the standard paragraph styles shared by the editor and conversion.
 */
public final class DocumentStyles
{
    private DocumentStyles()
    {
    }

    /* Build the same style registry for the editor and command-line conversion. */
    public static ImmutableMap<String, DocumentStyle> create(boolean dense)
    {
        /* Dense paragraphs trade blank lines for a first-line indent. */
        int spacing = dense ? 0 : 1;
        DocumentStyle plainText = DocumentStyle
                .builder("Plain text", "P")
                .setAbove(spacing)
                .setBelow(spacing)
                .setFirstIndent(dense ? 4 : 0)
                .build();

        /* Keep the order and names used by the Lua paragraph styles menu. */
        ImmutableMap.Builder<String, DocumentStyle> styles = ImmutableMap.<String, DocumentStyle>builder();
        for (DocumentStyle style : List.of(plainText,
                DocumentStyle
                        .builder("Heading #1", "H1")
                        .setAbove(3)
                        .setBelow(1)
                        .setNextStyle("P")
                        .build(),
                DocumentStyle
                        .builder("Heading #2", "H2")
                        .setAbove(2)
                        .setBelow(1)
                        .setNextStyle("P")
                        .build(),
                DocumentStyle
                        .builder("Heading #3", "H3")
                        .setAbove(1)
                        .setBelow(1)
                        .setNextStyle("P")
                        .build(),
                DocumentStyle
                        .builder("Heading #4", "H4")
                        .setAbove(1)
                        .setBelow(1)
                        .setNextStyle("P")
                        .build(),
                DocumentStyle
                        .builder("Indented text", "Q")
                        .setAbove(1)
                        .setBelow(1)
                        .setIndent(4)
                        .build(),
                DocumentStyle
                        .builder("List item with bullet", "LB")
                        .setAbove(1)
                        .setBelow(1)
                        .setIndent(4)
                        .setBullet("-")
                        .setList(true)
                        .build(),
                DocumentStyle
                        .builder("List item with number", "LN")
                        .setAbove(1)
                        .setBelow(1)
                        .setIndent(4)
                        .setNumbered(true)
                        .setList(true)
                        .build(),
                DocumentStyle
                        .builder("List item without bullet", "L")
                        .setAbove(1)
                        .setBelow(1)
                        .setIndent(4)
                        .setList(true)
                        .build(),
                DocumentStyle
                        .builder("Indented text, run together", "V")
                        .setIndent(4)
                        .build(),
                DocumentStyle
                        .builder("Preformatted text", "PRE")
                        .setIndent(4)
                        .build(),
                DocumentStyle
                        .builder("Raw data exported to output file", "RAW")
                        .build()))
            styles.put(style.name(), style);
        return styles.buildOrThrow();
    }
}
