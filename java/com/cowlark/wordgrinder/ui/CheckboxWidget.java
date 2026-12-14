/* © 2026 David Given.
 * WordGrinder is licensed under the MIT open source licence. See COPYING.
 */

package com.cowlark.wordgrinder.ui;

import com.cowlark.wordgrinder.nativeinterface.Screen;
import lombok.Getter;
import lombok.Setter;
import lombok.experimental.Accessors;

/**
 * A boolean choice toggled with the space key.
 */
@Accessors(chain = true)
public class CheckboxWidget extends Widget<CheckboxWidget>
{
    /* Store the selected value and its descriptive label. */
    /**
     * Sets the checked state.
     */
    @Getter @Setter private boolean value;
    /**
     * Sets the descriptive label.
     */
    @Setter private String label = "Checkbox";
    /* Install this widget's keybindings. */
    public CheckboxWidget()
    {
        setFocusable(true);
        setKeybinding(
                " ", key -> {
                    value = !value;
                    changed();
                    draw();
                    return Action.NOP;
                });
    }

    /**
     * Creates a checkbox spanning one form row.
     */
    public static CheckboxWidget inRow(int row, String label, boolean value)
    {
        return new CheckboxWidget()
                .setBounds(1, row, -1, row)
                .setLabel(label)
                .setValue(value);
    }

    /* Highlight the choice and place the cursor when focused. */
    @Override
    public void draw()
    {
        /* Obtain the backend attached by Form.add(). */
        Screen screen = getScreen();

        /* Render the widget using its resolved bounds. */
        screen.write(getRealx1(), getRealy1(), screen.getBoundedString(label, getRealwidth() - 10));
        screen.setBright();
        screen.write(getRealx2() - 10, getRealy1(), value ? "> YES" : "> NO ");
        screen.setNormal();
        if (isFocus())
            screen.gotoXY(getRealx2() - 10, getRealy1());
    }
}
