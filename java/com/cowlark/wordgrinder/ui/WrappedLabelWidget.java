/* © 2026 David Given.
 * WordGrinder is licensed under the MIT open source licence. See COPYING.
 */

package com.cowlark.wordgrinder.ui;

import com.cowlark.wordgrinder.document.Paragraph;
import lombok.Setter;
import lombok.experimental.Accessors;

/**
 * A label laid out and drawn as an ordinary paragraph, without DrawWord events.
 */
@Accessors(chain = true)
public class WrappedLabelWidget extends Widget<WrappedLabelWidget>
{
    /**
     * Sets the text to wrap, preserving any embedded word styles.
     */
    @Setter private String value = "";
    /**
     * Selects double spacing after full stops without consulting document preferences.
     */
    @Setter private boolean fullStopSpaces;

    /* Build the ordinary paragraph shared by height calculation and drawing. */
    private Paragraph paragraph()
    {
        return Paragraph
                .builder()
                .setDocumentStyle("P")
                .setText(value)
                .build();
    }

    /* Let stretchy forms measure the same layout that drawing will use. */
    @Override
    public int calculateHeight()
    {
        return paragraph()
                .wrap(getRealwidth(), fullStopSpaces)
                .lines()
                .size();
    }

    /* Draw every wrapped line without invoking spellcheckers or other DrawWord listeners. */
    @Override
    public void draw()
    {
        Paragraph paragraph = paragraph();
        Paragraph.WrapData layout = paragraph.wrap(getRealwidth(), fullStopSpaces);
        for (int line = 0;
                line < layout
                        .lines()
                        .size();
                line++)
            paragraph.renderLine(layout
                    .lines()
                    .get(line), getRealx1(), getRealy1() + line, false, 0);
    }
}
