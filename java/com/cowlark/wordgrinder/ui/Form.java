/* © 2026 David Given.
 * WordGrinder is licensed under the MIT open source licence. See COPYING.
 */

package com.cowlark.wordgrinder.ui;

import com.cowlark.wordgrinder.nativeinterface.Screen;
import com.cowlark.wordgrinder.nativeinterface.Screen.InputEvent;
import com.cowlark.wordgrinder.nativeinterface.Screen.KeyInputEvent;
import com.cowlark.wordgrinder.nativeinterface.Screen.MouseInputEvent;
import com.cowlark.wordgrinder.ui.Widget.Action;
import lombok.Setter;
import lombok.experimental.Accessors;
import com.google.common.base.Preconditions;
import org.jspecify.annotations.Nullable;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.BiFunction;
import java.util.function.Function;

/**
 * A modal form, translated from Form.Run in forms.lua.
 * Build with new Form(ui).setTitle("Title").add(widget).on("KEY_RETURN", Action.CONFIRM).run().
 * Coordinates are relative to the form; negative bounds count back from its size.
 */
@Accessors(chain = true)
public final class Form
{
    /* Keep the UI and its screen together with the widgets and form-level bindings. */
    private final Ui ui;
    private final Screen screen;
    private final List<Widget<?>> widgets = new ArrayList<>();
    private final Map<String, BiFunction<Form, String, Action>> actions = new HashMap<>();

    /* Missing dimensions select the Lua 'large' size; focus is selected on first draw. */
    /**
     * Sets the title drawn on the top border.
     */
    @Setter private String title = "";
    private @Nullable Integer width;
    private @Nullable Integer height;
    /**
     * Adds the calculated height of the first widget spanning positive to negative rows.
     */
    @Setter private boolean stretchy;
    private boolean transientDisplay;
    private @Nullable Widget<?> focus;
    /**
     * Supplies the backdrop redraw operation, called before laying out the form.
     */
    @Setter private @Nullable Runnable redraw;
    /**
     * Draws optional help text beneath the widgets, inside an extra row of the box.
     */
    @Setter private @Nullable String helpText;

    /* Obtain the same injected screen used by the UI drawing helpers. */
    public Form(Ui ui)
    {
        this.ui = ui;
        screen = ui.getScreen();
    }

    /* Negative widget coordinates are measured from the form's far edge. */
    private static int resolveSize(int size, int bound)
    {
        return size < 0 ? size + bound : size;
    }

    /**
     * Appends a widget, preserving drawing, hit-testing and focus order.
     */
    public Form add(Widget<?> widget)
    {
        widget.attachScreen(screen);
        widgets.add(widget);
        return this;
    }

    /**
     * Sets the interior width in cells; by default it is six sevenths of the screen.
     */
    public Form setWidth(int width)
    {
        this.width = width;
        return this;
    }

    /**
     * Sets the interior height in cells; by default it is five sixths of the screen.
     */
    public Form setHeight(int height)
    {
        this.height = height;
        return this;
    }

    /**
     * Sets both fixed dimensions.
     */
    public Form setSize(int width, int height)
    {
        return setWidth(width).setHeight(height);
    }

    /**
     * Selects a widget already added to the form as its initial focus.
     */
    public Form setFocus(Widget<?> widget)
    {
        Preconditions.checkArgument(widgets.contains(widget), "The focused widget must belong to the form");
        focus = widget;
        return this;
    }

    /**
     * Binds both Enter key names to the same action.
     */
    public Form onEnter(Action action)
    {
        return on("KEY_RETURN", action).on("KEY_ENTER", action);
    }

    /**
     * Binds a key to a form command. Widget bindings take precedence.
     */
    public Form on(String key, Action action)
    {
        return on(key, (form, pressedKey) -> action);
    }

    /**
     * Binds a key to a callback receiving this form and the key name.
     */
    public Form on(String key, BiFunction<Form, String, Action> action)
    {
        actions.put(key, action);
        return this;
    }

    /**
     * Redraws transient screen contents after the next input event, before dispatching it.
     */
    public Form invalidate()
    {
        transientDisplay = true;
        return this;
    }

    /**
     * Runs the form until confirmation, cancellation or a UI quit request.
     */
    public boolean run()
    {
        /* Draw once before entering the modal input loop. */
        draw();
        while (!ui.isQuitting())
        {
            screen.hideCursor();
            InputEvent event = focus != null ? ui.getCharWithBlinkingCursor() : screen.getEvent();
            if (transientDisplay)
                draw();

            /* Handle backend lifecycle events before user bindings. */
            if (event instanceof KeyInputEvent key)
            {
                if (key
                        .key()
                        .equals("KEY_RESIZE"))
                    draw();
                if (key
                        .key()
                        .equals("KEY_QUIT"))
                {
                    ui.requestQuit();
                    return false;
                }
            }

            /* Execute the selected command, leaving NOP and unhandled events in the loop. */
            Action action = event instanceof MouseInputEvent mouse ?
                    mouse(mouse) :
                    key((KeyInputEvent) event);
            if (action == Action.CANCEL)
                return false;
            if (action == Action.CONFIRM)
                return true;
            if (action == Action.REDRAW)
                draw();
        }
        return false;
    }

    /* Recalculate geometry and initialise widgets whenever the form is redrawn. */
    private void draw()
    {
        int[] screenSize = screen.getScreenSize();
        if (focus == null)
        {
            for (Widget<?> widget : widgets)
            {
                if (widget.isFocusable())
                {
                    focus = widget;
                    break;
                }
            }
        }
        for (Widget<?> widget : widgets)
            widget.init();
        if (redraw != null)
            redraw.run();

        /* Size stretchy forms using the first widget which spans the flexible region. */
        int realwidth = width != null ? width : screenSize[0] * 6 / 7;
        int realheight = height != null ? height : screenSize[1] * 5 / 6;
        if (stretchy)
        {
            for (Widget<?> widget : widgets)
            {
                if (widget.getY1() > 0 && widget.getY2() < 0)
                {
                    widget.setRealx1(resolveSize(widget.getX1(), realwidth));
                    widget.setRealx2(resolveSize(widget.getX2(), realwidth));
                    widget.setRealwidth(widget.getRealx2() - widget.getRealx1());
                    realheight += widget.calculateHeight();
                    break;
                }
            }
        }

        /* Centre the form and resolve the requested bounds of each widget. */
        int realx = Math.floorDiv(screenSize[0] - realwidth, 2);
        int realy = Math.floorDiv(screenSize[1] - realheight, 2);
        for (Widget<?> widget : widgets)
        {
            widget.setRealx1(resolveSize(widget.getX1(), realwidth) + realx);
            widget.setRealy1(resolveSize(widget.getY1(), realheight) + realy);
            widget.setRealx2(resolveSize(widget.getX2(), realwidth) + realx);
            widget.setRealy2(resolveSize(widget.getY2(), realheight) + realy);
            widget.setRealwidth(widget.getRealx2() - widget.getRealx1());
            widget.setRealheight(widget.getRealy2() - widget.getRealy1());
        }

        /* Draw the frame, optional help row and all widgets in the control colours. */
        ui.setColour("ControlFG", "ControlBG");
        ui.drawTitledBox(
                realx - 1,
                realy - 1,
                realwidth,
                realheight + (helpText != null ? 1 : 0),
                title);
        if (helpText != null)
            ui.centreInField(realx, realy + realheight, realwidth, "<" + helpText + ">");
        screen.gotoXY(screenSize[0] - 1, screenSize[1] - 1);
        for (Widget<?> widget : widgets)
        {
            widget.setFocus(widget == focus);
            widget.draw();
        }
        transientDisplay = false;
    }

    /* Search widget bindings, cancellation, form bindings, navigation, then generic keys. */
    private Action key(KeyInputEvent event)
    {
        String key = event.key();
        if (focus != null)
        {
            Function<String, Action> binding = focus.getKeybinding(key);
            if (binding != null)
                return binding.apply(key);
        }
        if (key.equals("KEY_^C") || key.equals("KEY_ESCAPE"))
            return Action.CANCEL;
        BiFunction<Form, String, Action> binding = actions.get(key);
        if (binding != null)
            return binding.apply(this, key);
        if (key.equals("KEY_UP"))
            return moveFocus(-1);
        if (key.equals("KEY_DOWN"))
            return moveFocus(1);
        return focus != null ? focus.key(event) : Action.NOP;
    }

    /* Wrap around the widget list while skipping widgets which cannot take focus. */
    private Action moveFocus(int direction)
    {
        if (focus == null)
            return Action.NOP;
        int start = widgets.indexOf(focus);
        for (int step = 1; step < widgets.size(); step++)
        {
            Widget<?> widget = widgets.get(Math.floorMod(start + direction * step, widgets.size()));
            if (widget.isFocusable())
            {
                focus = widget;
                return Action.REDRAW;
            }
        }
        return Action.NOP;
    }

    /* Hit-test in insertion order; button events may transfer focus before dispatch. */
    private Action mouse(MouseInputEvent event)
    {
        for (Widget<?> widget : widgets)
        {
            if (event.x() >= widget.getRealx1() && event.x() <= widget.getRealx2() &&
                    event.y() >= widget.getRealy1() && event.y() <= widget.getRealy2())
            {
                Action action = null;
                if (event.b() && widget.isFocusable())
                {
                    focus = widget;
                    action = widget.click(event);
                }
                if (action == null)
                    action = widget.mouse(event);
                return action != null ? action : Action.REDRAW;
            }
        }
        return Action.NOP;
    }
}
