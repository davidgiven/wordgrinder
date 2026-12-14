/* © 2026 David Given.
 * WordGrinder is licensed under the MIT open source licence. See COPYING.
 */

package com.cowlark.wordgrinder.ui;

import com.cowlark.wordgrinder.nativeinterface.Screen;
import lombok.Setter;
import lombok.experimental.Accessors;

/**
 * A single line of aligned text.
 */
@Accessors(chain = true)
public class LabelWidget extends Widget<LabelWidget>
{
    /**
     * Sets the text alignment.
     */
    @Setter private Alignment align = Alignment.CENTRE;
    /**
     * Sets the displayed text.
     */
    @Setter private String value = "";

    /* Clear the field before drawing its aligned contents. */
    @Override
    public void draw()
    {
        /* Obtain the backend attached by Form.add(). */
        Screen screen = getScreen();

        /* Render the widget using its resolved bounds. */
        int offset = switch (align)
        {
            case LEFT -> 0;
            case RIGHT -> getRealwidth() - screen.getStringWidth(value);
            case CENTRE -> Math.floorDiv(getRealwidth() - screen.getStringWidth(value), 2);
        };
        screen.write(getRealx1(), getRealy1(), " ".repeat(getRealwidth()));
        screen.write(getRealx1() + offset, getRealy1(), value);
    }

    /* Labels default to centred text. */
    public enum Alignment
    {LEFT, RIGHT, CENTRE}
}
