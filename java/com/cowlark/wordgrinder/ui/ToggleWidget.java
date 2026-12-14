/* © 2026 David Given.
 * WordGrinder is licensed under the MIT open source licence. See COPYING.
 */

package com.cowlark.wordgrinder.ui;

import com.cowlark.wordgrinder.nativeinterface.Screen;
import lombok.Getter;
import lombok.Setter;
import lombok.experimental.Accessors;
import java.util.List;

/**
 * A choice from a nonempty list; value is a zero-based index.
 */
@Accessors(chain = true)
public class ToggleWidget extends Widget<ToggleWidget>
{
    /* Start with a single default choice. */
    /**
     * Sets the available choices.
     */
    @Setter private List<String> values = List.of("Default");
    /**
     * Sets the zero-based selected choice.
     */
    @Getter @Setter private int value;
    /**
     * Sets the descriptive label.
     */
    @Setter private String label = "Toggle";

    /* Arrow keys stop at the ends; space cycles through all choices. */
    public ToggleWidget()
    {
        setFocusable(true);
        setKeybinding(
                "KEY_LEFT", key -> {
                    if (value != 0)
                    {
                        value--;
                        draw();
                    }
                    return Action.NOP;
                });
        setKeybinding(
                "KEY_RIGHT", key -> {
                    if (value != values.size() - 1)
                    {
                        value++;
                        draw();
                    }
                    return Action.NOP;
                });
        setKeybinding(
                " ", key -> {
                    value = (value + 1) % values.size();
                    draw();
                    return Action.NOP;
                });
    }

    /* Show arrows only where another choice is available. */
    @Override
    public void draw()
    {
        /* Obtain the backend attached by Form.add(). */
        Screen screen = getScreen();

        /* Render the widget using its resolved bounds. */
        screen.write(getRealx1(), getRealy1(), " ".repeat(getRealwidth()));
        screen.write(getRealx1(), getRealy1(), screen.getBoundedString(label, getRealwidth() - 2));
        String text = (value == 0 ? "  " : "< ") + values.get(value) +
                (value == values.size() - 1 ? "  " : " >");
        screen.setBright();
        screen.write(getRealx2() - 12, getRealy1(), text);
        screen.setNormal();
        if (isFocus())
            screen.gotoXY(getRealx2() - 10, getRealy1());
    }
}
