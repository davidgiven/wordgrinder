/* © 2026 David Given.
 * WordGrinder is licensed under the MIT open source licence. See COPYING.
 */

package com.cowlark.wordgrinder.ui;

import com.cowlark.wordgrinder.nativeinterface.Screen;
import lombok.Getter;
import lombok.Setter;
import lombok.experimental.Accessors;

/**
 * An editable line. Cursor and offset are UTF-16 indices at code-point boundaries.
 */
@Accessors(chain = true)
public class TextFieldWidget extends Widget<TextFieldWidget>
{
    /* A negative initial cursor means the end of the initial value. */
    /**
     * Sets the editable text.
     */
    @Getter @Setter private String value = "";
    /**
     * Sets the UTF-16 cursor index; -1 selects the end during initialisation.
     */
    @Getter @Setter private int cursor = -1;
    /**
     * Sets the UTF-16 index of the first visible code point.
     */
    @Getter @Setter private int offset;
    /**
     * Sets whether the initial text is replaced by the first edit.
     */
    @Getter @Setter private boolean transientValue;

    /* Bind editing operations to this field. */
    public TextFieldWidget()
    {
        setFocusable(true);
        setKeybinding(
                "KEY_LEFT", key -> {
                    transientValue = false;
                    if (cursor > 0)
                    {
                        cursor = value.offsetByCodePoints(cursor, -1);
                        draw();
                    }
                    return Action.NOP;
                });
        setKeybinding(
                "KEY_RIGHT", key -> {
                    transientValue = false;
                    if (cursor < value.length())
                    {
                        cursor = value.offsetByCodePoints(cursor, 1);
                        draw();
                    }
                    return Action.NOP;
                });
        setKeybinding(
                "KEY_HOME", key -> {
                    transientValue = false;
                    cursor = 0;
                    draw();
                    return Action.NOP;
                });
        setKeybinding(
                "KEY_END", key -> {
                    transientValue = false;
                    cursor = value.length();
                    draw();
                    return Action.NOP;
                });
        setKeybinding(
                "KEY_BACKSPACE", key -> {
                    discardTransientValue();
                    if (cursor > 0)
                    {
                        int previous = value.offsetByCodePoints(cursor, -1);
                        value = value.substring(0, previous) + value.substring(cursor);
                        cursor = previous;
                        changed();
                        draw();
                    }
                    return Action.NOP;
                });
        setKeybinding(
                "KEY_DELETE", key -> {
                    discardTransientValue();
                    if (cursor < value.length())
                    {
                        value = value.substring(0, cursor) +
                                value.substring(value.offsetByCodePoints(cursor, 1));
                        changed();
                        draw();
                    }
                    return Action.NOP;
                });
        setKeybinding(
                "KEY_^U", key -> {
                    discardTransientValue();
                    cursor = 0;
                    offset = 0;
                    value = "";
                    changed();
                    draw();
                    return Action.NOP;
                });
    }

    /* Preserve explicit cursor positions across redraws. */
    @Override
    public void init()
    {
        if (cursor < 0)
            cursor = value.length();
    }

    /* Replace transient initial text on the first editing operation. */
    private void discardTransientValue()
    {
        if (transientValue)
        {
            value = "";
            cursor = 0;
            offset = 0;
            transientValue = false;
        }
    }

    /* Scroll by whole code points until the cursor fits in the field. */
    @Override
    public void draw()
    {
        /* Obtain the backend attached by Form.add(). */
        Screen screen = getScreen();

        /* Render the widget using its resolved bounds. */
        screen.setBright();
        screen.write(getRealx1(), getRealy1() + 1, (screen.useUnicode() ? "▔" : " ").repeat(getRealwidth()));
        screen.write(getRealx1(), getRealy1(), " ".repeat(getRealwidth()));
        screen.setNormal();
        if (cursor < offset)
            offset = cursor;
        while (offset < cursor &&
                screen.getStringWidth(value.substring(offset, cursor)) > getRealwidth())
            offset = value.offsetByCodePoints(offset, 1);

        /* Highlight transient text and position the cursor by terminal cell width. */
        String text = screen.getBoundedString(value.substring(offset), getRealwidth());
        screen.setBright();
        if (transientValue)
            screen.setReverse();
        screen.write(getRealx1(), getRealy1(), text);
        screen.setNormal();
        if (isFocus())
            screen.gotoXY(getRealx1() + screen.getStringWidth(value.substring(offset, cursor)), getRealy1());
    }

    /* Convert a mouse column into a code-point boundary, including wide characters. */
    @Override
    public Action click(Screen.MouseInputEvent event)
    {
        Screen screen = getScreen();
        int column = event.x() - getRealx1();
        if (column < 0)
            return Action.NOP;
        int position = offset;
        int width = 0;
        while (position < value.length())
        {
            int next = value.offsetByCodePoints(position, 1);
            int nextWidth = screen.getStringWidth(value.substring(position, next));
            if (width + nextWidth > column)
                break;
            width += nextWidth;
            position = next;
        }
        if (column > width && position == value.length())
            return Action.NOP;
        cursor = position;
        return Action.REDRAW;
    }

    /* Insert character events; leave unhandled symbolic keys alone. */
    @Override
    public Action key(Screen.KeyInputEvent event)
    {
        String text = event.key();
        if (!text.startsWith("KEY_"))
        {
            discardTransientValue();
            value = value.substring(0, cursor) + text + value.substring(cursor);
            cursor += text.length();
            changed();
            draw();
        }
        return Action.NOP;
    }
}
