/* © 2026 David Given.
 * WordGrinder is licensed under the MIT open source licence. See COPYING.
 */

package com.cowlark.wordgrinder.ui;

import com.cowlark.wordgrinder.nativeinterface.Screen;
import com.google.common.base.Preconditions;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.Setter;
import org.jspecify.annotations.Nullable;
import java.util.HashMap;
import java.util.Map;
import java.util.function.Function;

/**
 * Base for form widgets. Coordinates and collection indices are zero-based.
 * The self type preserves concrete widget setters in fluent configuration chains.
 */
public abstract class Widget<T extends Widget<T>>
{
    /* Bind handlers to this instance, independently of its overridable methods. */
    private final Map<String, Function<String, Action>> keybindings = new HashMap<>();
    /* Keep requested bounds separate from the bounds assigned by the form. */
    @Getter private int x1, y1, x2, y2;
    @Getter @Setter(AccessLevel.PACKAGE) private int realx1, realy1, realx2, realy2, realwidth, realheight;
    @Getter private boolean focusable;
    @Getter @Setter(AccessLevel.PACKAGE) private boolean focus;
    /* The owning form attaches its screen when this widget is added. */
    private @Nullable Screen screen;

    /* Preserve the concrete widget type through inherited fluent setters. */
    @SuppressWarnings("unchecked")
    protected final T self()
    {
        return (T) this;
    }

    /* Only the form supplies the backend; construction and configuration need none. */
    final void attachScreen(Screen screen)
    {
        this.screen = screen;
    }

    /**
     * Returns the owning form's screen; drawing requires the widget to have been added.
     */
    protected final Screen getScreen()
    {
        Preconditions.checkState(screen != null, "Add the widget to a form before drawing it");
        return screen;
    }

    /**
     * Sets the requested left bound.
     */
    public T setX1(int x1)
    {
        this.x1 = x1;
        return self();
    }

    /**
     * Sets the requested top bound.
     */
    public T setY1(int y1)
    {
        this.y1 = y1;
        return self();
    }

    /**
     * Sets the requested right bound.
     */
    public T setX2(int x2)
    {
        this.x2 = x2;
        return self();
    }

    /**
     * Sets the requested bottom bound.
     */
    public T setY2(int y2)
    {
        this.y2 = y2;
        return self();
    }

    /**
     * Sets whether the widget can receive focus.
     */
    public T setFocusable(boolean focusable)
    {
        this.focusable = focusable;
        return self();
    }

    /**
     * Sets the requested bounds; negative values count back from the form's size.
     */
    public T setBounds(int x1, int y1, int x2, int y2)
    {
        return setX1(x1)
                .setY1(y1)
                .setX2(x2)
                .setY2(y2);
    }

    /**
     * Installs or replaces a keybinding on this widget.
     */
    public T setKeybinding(String key, Function<String, Action> action)
    {
        keybindings.put(key, action);
        return self();
    }

    /* Look up the handler registered for a widget key. */
    final @Nullable Function<String, Action> getKeybinding(String key)
    {
        return keybindings.get(key);
    }

    /* Supply defaults for the optional Lua widget hooks. */
    public void init()
    {
    }

    public int calculateHeight()
    {
        return 1;
    }

    public Action changed()
    {
        return Action.NOP;
    }

    public Action key(Screen.KeyInputEvent event)
    {
        return Action.NOP;
    }

    /**
     * Returns null when no click handler is installed, allowing mouse fallback.
     */
    public @Nullable Action click(Screen.MouseInputEvent event)
    {
        return null;
    }

    /**
     * Handles other mouse events; null requests the form's default redraw.
     */
    public @Nullable Action mouse(Screen.MouseInputEvent event)
    {
        return null;
    }

    public Action action(Screen.InputEvent event)
    {
        return Action.NOP;
    }

    /* Each concrete widget supplies its own drawing operation. */
    public abstract void draw();

    /* Represent the commands understood by a future form runner. */
    public enum Action
    {
        NOP, CONFIRM, REDRAW, CANCEL
    }
}
