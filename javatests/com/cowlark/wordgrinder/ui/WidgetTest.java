package com.cowlark.wordgrinder.ui;

import com.cowlark.wordgrinder.nativeinterface.Screen;
import com.google.common.collect.ImmutableList;
import org.junit.Test;
import java.util.List;

import static com.cowlark.wordgrinder.ui.BrowserWidget.itemOf;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.fail;

/**
 * Exercises widget state transitions without requiring the native screen backend.
 */
public class WidgetTest
{
    /* Dispatch through the public binding map just as a form runner would. */
    private static Widget.Action press(Widget<?> widget, String key)
    {
        return widget.keybindings
                .get(key)
                .apply(key);
    }

    /* Navigation and deletion must never split a supplementary code point. */
    @Test
    public void editsSupplementaryCharacters()
    {
        Field field = new Field();
        field.value = "a😀b";
        field.init();
        press(field, "KEY_LEFT");
        assertThat(field.cursor).isEqualTo(3);
        press(field, "KEY_LEFT");
        assertThat(field.cursor).isEqualTo(1);
        press(field, "KEY_RIGHT");
        assertThat(field.cursor).isEqualTo(3);
        press(field, "KEY_BACKSPACE");
        assertThat(field.value).isEqualTo("ab");
        assertThat(field.cursor).isEqualTo(1);
        field.key(new Screen.KeyInputEvent("😀"));
        assertThat(field.value).isEqualTo("a😀b");
        assertThat(field.cursor).isEqualTo(3);
        press(field, "KEY_LEFT");
        press(field, "KEY_DELETE");
        assertThat(field.value).isEqualTo("ab");
        assertThat(field.cursor).isEqualTo(1);
        assertThat(field.changes).isEqualTo(3);
    }

    /* Editing replaces transient text, whereas navigation keeps it. */
    @Test
    public void handlesTransientTextAndSymbolicKeys()
    {
        Field field = new Field();
        field.value = "initial";
        field.transientValue = true;
        field.init();
        field.init();
        assertThat(field.cursor).isEqualTo(7);
        field.key(new Screen.KeyInputEvent("KEY_UNKNOWN"));
        assertThat(field.transientValue).isTrue();
        field.key(new Screen.KeyInputEvent("😀"));
        assertThat(field.value).isEqualTo("😀");
        assertThat(field.cursor).isEqualTo(2);
        assertThat(field.transientValue).isFalse();
        field.transientValue = true;
        press(field, "KEY_HOME");
        assertThat(field.transientValue).isFalse();
        assertThat(field.value).isEqualTo("😀");
        press(field, "KEY_END");
        assertThat(field.cursor).isEqualTo(2);
        press(field, "KEY_^U");
        assertThat(field.value).isEqualTo("");
        assertThat(field.offset).isEqualTo(0);
        assertThat(field.cursor).isEqualTo(0);
        assertThat(field.changes).isEqualTo(2);
    }

    /* Each checkbox owns its bindings and emits a change on space. */
    @Test
    public void checkboxBindingsBelongToTheirInstance()
    {
        class Checkbox extends CheckboxWidget
        {
            int changes;

            @Override
            public void draw()
            {
            }

            @Override
            public Action changed()
            {
                changes++;
                return Action.NOP;
            }
        }
        Checkbox first = new Checkbox();
        Checkbox second = new Checkbox();
        assertThat(press(first, " ")).isEqualTo(Widget.Action.NOP);
        assertThat(first.value).isTrue();
        assertThat(second.value).isFalse();
        assertThat(first.changes).isEqualTo(1);
        press(first, " ");
        assertThat(first.value).isFalse();
    }

    /* Toggle arrows stop at the ends, while space wraps around. */
    @Test
    public void toggleStopsAndCycles()
    {
        ToggleWidget toggle = new ToggleWidget()
        {
            @Override
            public void draw()
            {
            }
        };
        toggle.values = List.of("one", "two");
        press(toggle, "KEY_LEFT");
        assertThat(toggle.value).isEqualTo(0);
        press(toggle, "KEY_RIGHT");
        press(toggle, "KEY_RIGHT");
        assertThat(toggle.value).isEqualTo(1);
        press(toggle, " ");
        assertThat(toggle.value).isEqualTo(0);
    }

    /* Browser navigation propagates the change hook's command and clamps pages. */
    @Test
    public void browserNavigatesAndKeepsSelectionVisible()
    {
        class Browser extends BrowserWidget<String>
        {
            int changes;

            @Override
            public void draw()
            {
                adjustOffset();
            }

            @Override
            public Action changed()
            {
                changes++;
                return Action.CONFIRM;
            }
        }
        Browser browser = new Browser();
        browser.realheight = 4;
        ImmutableList.Builder<BrowserWidget.Item<String>> items = ImmutableList.<BrowserWidget.Item<String>>builder();
        for (int i = 0; i < 10; i++)
            items.add(itemOf("" + i, "item", null));
        browser.setData(items.build());
        assertThat(press(browser, "KEY_UP")).isEqualTo(Widget.Action.NOP);
        assertThat(press(browser, "KEY_DOWN")).isEqualTo(Widget.Action.CONFIRM);
        assertThat(browser.cursor).isEqualTo(1);
        assertThat(browser.getSelectedItem()).isEqualTo(itemOf("1", "item", null));
        assertThat(browser.offset).isEqualTo(0);
        press(browser, "KEY_PGDN");
        assertThat(browser.cursor).isEqualTo(3);
        assertThat(browser.offset).isEqualTo(1);
        for (int i = 0; i < 10; i++)
            press(browser, "KEY_PGDN");
        assertThat(browser.cursor).isEqualTo(9);
        assertThat(browser.offset).isEqualTo(7);
        int changes = browser.changes;
        assertThat(press(browser, "KEY_DOWN")).isEqualTo(Widget.Action.NOP);
        assertThat(browser.changes).isEqualTo(changes);
        press(browser, "KEY_PGUP");
        assertThat(browser.cursor).isEqualTo(7);
    }

    /* Empty lists remain stable under every navigation binding. */
    @Test
    public void browserAcceptsEmptyData()
    {
        BrowserWidget<String> browser = new BrowserWidget<String>()
        {
            @Override
            public void draw()
            {
                fail("Empty navigation must not redraw");
            }
        };
        browser.setData();
        browser.realheight = 6;
        for (String key : List.of("KEY_UP", "KEY_DOWN", "KEY_PGUP", "KEY_PGDN"))
            assertThat(press(browser, key)).isEqualTo(Widget.Action.NOP);
        assertThat(browser.cursor).isEqualTo(0);
        assertThat(browser.getSelectedItem()).isNull();
    }

    /* Replace native drawing with observations of change notifications. */
    private static class Field extends TextFieldWidget
    {
        int changes;

        @Override
        public void draw()
        {
        }

        @Override
        public Action changed()
        {
            changes++;
            return Action.NOP;
        }
    }
}
