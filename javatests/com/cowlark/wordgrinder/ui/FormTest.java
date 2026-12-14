package com.cowlark.wordgrinder.ui;

import com.cowlark.wordgrinder.nativeinterface.Colour;
import com.cowlark.wordgrinder.nativeinterface.Screen.KeyInputEvent;
import com.cowlark.wordgrinder.nativeinterface.Screen.MouseInputEvent;
import com.cowlark.wordgrinder.ui.Widget.Action;
import com.google.common.collect.ImmutableList;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import static com.cowlark.wordgrinder.ui.BrowserWidget.itemOf;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.fail;
import static org.mockito.Mockito.doReturn;

/**
 * Exercises modal form layout and input dispatch through an injected screen.
 */
public class FormTest
{
    @Rule public final TemporaryFolder files = new TemporaryFolder();

    /* Typing changes the highlighted item, and list navigation updates the filename. */
    @Test
    public void browserSynchronisesTheListAndFilename()
    {
        TestScreen screen = TestScreen.create();
        Browser browser = new Browser(new Ui(screen));
        List<BrowserWidget.Item<String>> items = List.of(itemOf("apple", "apple", "apple"),
                itemOf("banana", "banana", "banana"),
                itemOf("cherry", "cherry", "cherry"));
        for (String key : List.of("b", "KEY_DOWN", "KEY_RETURN"))
            screen.events.add(new KeyInputEvent(key));
        assertThat(browser.run("Browse", "Directory", "File:", items)).isEqualTo("cherry");

        /* Parent navigation confirms immediately, while Escape cancels. */
        screen.events.add(new KeyInputEvent("KEY_^P"));
        assertThat(browser.run("Browse", "Directory", "File:", items)).isEqualTo("..");
        screen.events.add(new KeyInputEvent("KEY_ESCAPE"));
        assertThat(browser.run("Browse", "Directory", "File:", items)).isNull();
    }

    /* Tab extends the common prefix and completes a unique directory with a slash. */
    @Test
    public void browserCompletesPaths() throws IOException
    {
        files.newFile("apple");
        files.newFile("apricot");
        files.newFolder("banana");
        TestScreen screen = TestScreen.create();
        Browser browser = new Browser(new Ui(screen));
        String path = files
                .getRoot()
                .getAbsolutePath() + "/";

        screen.events.add(new KeyInputEvent("KEY_TAB"));
        screen.events.add(new KeyInputEvent("KEY_RETURN"));
        assertThat(browser.run("Browse", "Directory", "File:",
                List.of(itemOf(path + "a", "a", null))))
                .isEqualTo(path + "ap");

        screen.events.add(new KeyInputEvent("KEY_^I"));
        screen.events.add(new KeyInputEvent("KEY_ENTER"));
        assertThat(browser.run("Browse", "Directory", "File:",
                List.of(itemOf(path + "ban", "ban", null))))
                .isEqualTo(path + "banana/");
    }

    /* Builder configuration controls fixed geometry, captions, backdrop and colours. */
    @Test
    public void buildsAndConfirmsForm()
    {
        TestScreen screen = TestScreen.create();
        Ui ui = new Ui(screen);
        ui.setTheme("Classic");
        Probe widget = new Probe(true);
        int[] backdrop = {0};
        screen.events.add(new KeyInputEvent("KEY_RETURN"));
        Form form = new Form(ui)
                .setTitle("Example")
                .setSize(20, 6)
                .setHelpText("Help")
                .setRedraw(() -> {
                    assertThat(widget.initialisations).isEqualTo(1);
                    backdrop[0]++;
                })
                .add(widget)
                .on("KEY_RETURN", Action.CONFIRM);
        assertThat(form.run()).isTrue();
        assertThat(backdrop[0]).isEqualTo(1);
        assertThat(widget.draws).isEqualTo(1);
        assertThat(widget.isFocus()).isTrue();
        assertThat(widget.getRealx1()).isEqualTo(31);
        assertThat(widget.getRealy1()).isEqualTo(10);
        assertThat(widget.getRealx2()).isEqualTo(49);
        assertThat(widget.getRealy2()).isEqualTo(14);
        assertThat(widget.getRealwidth()).isEqualTo(18);
        assertThat(widget.getRealheight()).isEqualTo(4);
        assertThat(screen.writes).contains("36,8:Example");
        assertThat(screen.writes).contains("37,15:<Help>");
        assertThat(screen.foreground).isEqualTo(new Colour(1, 1, 1));
        assertThat(screen.background).isEqualTo(new Colour(0, 0, 0));
    }

    /* Large dimensions and negative widget bounds must be recalculated on resize. */
    @Test
    public void resizesLargeForms()
    {
        TestScreen screen = TestScreen.create();
        doReturn(new int[]{80, 24}, new int[]{100, 30})
                .when(screen)
                .getScreenSize();
        Probe widget = new Probe(true);
        screen.events.add(new KeyInputEvent("KEY_RESIZE"));
        screen.events.add(new KeyInputEvent("KEY_ESCAPE"));
        assertThat(new Form(new Ui(screen))
                .add(widget)
                .run()).isFalse();
        assertThat(widget.widths).containsExactly(66, 83);
        assertThat(widget.getRealx1()).isEqualTo(8);
        assertThat(widget.getRealy1()).isEqualTo(3);
        assertThat(widget.getRealx2()).isEqualTo(91);
        assertThat(widget.getRealy2()).isEqualTo(26);
        assertThat(widget.initialisations).isEqualTo(2);
    }

    /* Stretchy layout measures only the first flexible widget and does not accumulate height. */
    @Test
    public void calculatesStretchyHeightOnEveryRedraw()
    {
        TestScreen screen = TestScreen.create();
        List<Integer> measuredWidths = new ArrayList<>();
        Probe widget = new Probe(false)
        {
            @Override
            public int calculateHeight()
            {
                measuredWidths.add(getRealwidth());
                return 3;
            }
        };
        Probe second = new Probe(false)
        {
            @Override
            public int calculateHeight()
            {
                fail("Only the first flexible widget is measured");
                return 0;
            }
        };
        screen.events.add(new KeyInputEvent("r"));
        screen.events.add(new KeyInputEvent("KEY_RETURN"));
        assertThat(new Form(new Ui(screen))
                .setSize(20, 2)
                .setStretchy(true)
                .add(widget)
                .add(second)
                .on("r", Action.REDRAW)
                .on("KEY_RETURN", Action.CONFIRM)
                .run())
                .isTrue();
        assertThat(measuredWidths).containsExactly(18, 18);
        assertThat(widget.getRealy1()).isEqualTo(10);
        assertThat(widget.getRealy2()).isEqualTo(13);
        assertThat(widget.getRealheight()).isEqualTo(3);
        assertThat(screen.periods).isEmpty();
    }

    /* Widget bindings win over form bindings; form bindings win over navigation and generic keys
    . */
    @Test
    public void preservesKeyboardDispatchPrecedence()
    {
        TestScreen screen = TestScreen.create();
        Probe first = new Probe(true);
        Probe second = new Probe(true);
        List<String> bindings = new ArrayList<>();
        first.setKeybinding(
                "KEY_UP", key -> {
                    bindings.add("widget");
                    return Action.NOP;
                });
        for (String key : List.of("KEY_UP", "KEY_DOWN", "x", "KEY_RETURN"))
            screen.events.add(new KeyInputEvent(key));
        assertThat(new Form(new Ui(screen))
                .setSize(20, 6)
                .add(first)
                .add(second)
                .on(
                        "KEY_UP", (form, key) -> {
                            fail("The widget binding must win");
                            return Action.NOP;
                        })
                .on(
                        "KEY_DOWN", (form, key) -> {
                            bindings.add("form");
                            return Action.NOP;
                        })
                .on("KEY_RETURN", Action.CONFIRM)
                .run())
                .isTrue();
        assertThat(bindings).containsExactly("widget", "form");
        assertThat(first.keys).containsExactly("x");
        assertThat(first.isFocus()).isTrue();
        assertThat(second.isFocus()).isFalse();
    }

    /* Default navigation wraps, skips passive widgets and updates focus on redraw. */
    @Test
    public void cyclesFocusInBothDirections()
    {
        TestScreen screen = TestScreen.create();
        Probe first = new Probe(true);
        Probe passive = new Probe(false);
        Probe last = new Probe(true);
        for (String key : List.of("KEY_UP", "KEY_DOWN", "KEY_DOWN", "KEY_RETURN"))
            screen.events.add(new KeyInputEvent(key));
        assertThat(new Form(new Ui(screen))
                .setSize(20, 6)
                .add(first)
                .add(passive)
                .add(last)
                .on("KEY_RETURN", Action.CONFIRM)
                .run())
                .isTrue();
        assertThat(first.focusHistory).containsExactly(true, false, true, false);
        assertThat(last.focusHistory).containsExactly(false, true, false, true);
        assertThat(passive.focusHistory).containsExactly(false, false, false, false);
    }

    /* A lone focused widget must not hang when navigation cannot move elsewhere. */
    @Test
    public void singleWidgetNavigationIsStable()
    {
        TestScreen screen = TestScreen.create();
        Probe widget = new Probe(true);
        for (String key : List.of("KEY_UP", "KEY_DOWN", "KEY_ESCAPE"))
            screen.events.add(new KeyInputEvent(key));
        assertThat(new Form(new Ui(screen))
                .add(widget)
                .run()).isFalse();
        assertThat(widget.draws).isEqualTo(1);
    }

    /* Escape and Ctrl+C cancel before form bindings; explicit widget bindings may override them. */
    @Test
    public void cancellationRespectsWidgetOverrides()
    {
        for (String key : List.of("KEY_ESCAPE", "KEY_^C"))
        {
            TestScreen screen = TestScreen.create();
            screen.events.add(new KeyInputEvent(key));
            assertThat(new Form(new Ui(screen))
                    .on(key, Action.CONFIRM)
                    .run()).isFalse();
            Probe widget = new Probe(true);
            widget.setKeybinding(key, ignored -> Action.CONFIRM);
            screen.events.add(new KeyInputEvent(key));
            assertThat(new Form(new Ui(screen))
                    .add(widget)
                    .run()).isTrue();
        }
    }

    /* Mouse hits include the lower and right bounds and redraw when focus transfers. */
    @Test
    public void mouseClickTransfersFocus()
    {
        TestScreen screen = TestScreen.create();
        Probe first = new Probe(true);
        first.setX2(3);
        first.setY2(2);
        Probe second = new Probe(true);
        second.setX1(5);
        second.setX2(8);
        second.setY2(2);
        screen.events.add(new MouseInputEvent(38, 11, true, true));
        screen.events.add(new KeyInputEvent("KEY_RETURN"));
        assertThat(new Form(new Ui(screen))
                .setSize(20, 6)
                .add(first)
                .add(second)
                .on("KEY_RETURN", Action.CONFIRM)
                .run())
                .isTrue();
        assertThat(first.focusHistory).containsExactly(true, false);
        assertThat(second.focusHistory).containsExactly(false, true);
    }

    /* Non-button events reach the mouse hook without changing the current focus. */
    @Test
    public void mouseHookCanConfirmWithoutFocus()
    {
        TestScreen screen = TestScreen.create();
        Probe widget = new Probe(false)
        {
            @Override
            public Action mouse(MouseInputEvent event)
            {
                assertThat(event.b()).isFalse();
                assertThat(isFocus()).isFalse();
                return Action.CONFIRM;
            }
        };
        screen.events.add(new MouseInputEvent(32, 10, false, false));
        assertThat(new Form(new Ui(screen))
                .setSize(20, 6)
                .add(widget)
                .run()).isTrue();
        assertThat(screen.periods).isEmpty();
    }

    /* Transient display invalidation redraws before the next event is dispatched. */
    @Test
    public void invalidatedFormsRedrawBeforeDispatch()
    {
        TestScreen screen = TestScreen.create();
        Probe widget = new Probe(true);
        for (String key : List.of("overlay", "check"))
            screen.events.add(new KeyInputEvent(key));
        assertThat(new Form(new Ui(screen))
                .add(widget)
                .on(
                        "overlay", (form, key) -> {
                            form.invalidate();
                            return Action.NOP;
                        })
                .on(
                        "check", (form, key) -> {
                            assertThat(widget.draws).isEqualTo(2);
                            return Action.CONFIRM;
                        })
                .run())
                .isTrue();
    }

    /* Real widgets receive editing and toggle keys while unbound arrows move form focus. */
    @Test
    public void runsTextFieldAndCheckboxTogether()
    {
        TestScreen screen = TestScreen.create();
        TextFieldWidget field = new TextFieldWidget().setBounds(1, 1, -1, 2);
        CheckboxWidget checkbox = new CheckboxWidget().setBounds(1, 3, -1, 4);
        for (String key : List.of("😀", "KEY_DOWN", " ", "KEY_UP", "KEY_HOME", "A", "KEY_RETURN"))
            screen.events.add(new KeyInputEvent(key));
        assertThat(new Form(new Ui(screen))
                .setTitle("Edit")
                .setSize(30, 6)
                .add(field)
                .add(checkbox)
                .on("KEY_RETURN", Action.CONFIRM)
                .run())
                .isTrue();
        assertThat(field.getValue()).isEqualTo("A😀");
        assertThat(field.getCursor()).isEqualTo(1);
        assertThat(checkbox.isValue()).isTrue();
        assertThat(field.isFocus()).isTrue();
        assertThat(checkbox.isFocus()).isFalse();
    }

    /* Fluent base and concrete setters compose before Form.add supplies the shared screen. */
    @Test
    public void fluentlyConfiguredWidgetsShareTheFormScreen()
    {
        TestScreen screen = TestScreen.create();
        LabelWidget label = new LabelWidget()
                .setBounds(1, 1, -1, 2)
                .setFocusable(false)
                .setAlign(LabelWidget.Alignment.LEFT)
                .setValue("Fluent");
        DividerWidget divider = new DividerWidget().setBounds(1, 3, -1, 3);
        CheckboxWidget checkbox =
                new CheckboxWidget()
                        .setBounds(1, 4, -1, 5)
                        .setLabel("Check")
                        .setValue(false);
        ToggleWidget toggle = new ToggleWidget()
                .setX1(1)
                .setY1(6)
                .setX2(-1)
                .setY2(7)
                .setValues(List.of("First", "Second"))
                .setLabel("Mode")
                .setValue(0);
        TextFieldWidget field = new TextFieldWidget()
                .setBounds(1, 8, -1, 9)
                .setValue("Initial")
                .setCursor(-1)
                .setOffset(0)
                .setTransientValue(true);
        BrowserWidget<String> browser =
                new BrowserWidget<String>()
                        .setBounds(1, 10, -1, 13)
                        .setLabel("Items")
                        .setData(ImmutableList.of(itemOf("a", "First item", null),
                                itemOf("b", "Second item", null)))
                        .setCursor(0)
                        .setOffset(-1);
        for (String key : List.of(
                " ",
                "KEY_DOWN",
                "KEY_RIGHT",
                "KEY_DOWN",
                "x",
                "KEY_DOWN",
                "KEY_DOWN",
                "KEY_RETURN"))
            screen.events.add(new KeyInputEvent(key));
        assertThat(new Form(new Ui(screen))
                .setSize(40, 14)
                .add(label)
                .add(divider)
                .add(checkbox)
                .add(toggle)
                .add(field)
                .add(browser)
                .on("KEY_RETURN", Action.CONFIRM)
                .run())
                .isTrue();
        assertThat(screen.writes).contains("21,6:Fluent");
        assertThat(screen.writes).contains("21,8:" + "─".repeat(38));
        assertThat(checkbox.isValue()).isTrue();
        assertThat(toggle.getValue()).isEqualTo(1);
        assertThat(field.getValue()).isEqualTo("x");
        assertThat(field.isTransientValue()).isFalse();
        assertThat(browser.getCursor()).isEqualTo(1);
        assertThat(browser.isFocus()).isTrue();
    }

    /* Explicit focus is honoured, and a system quit is shared by all forms on the UI. */
    @Test
    public void quitStateIsSharedAndCanBeCancelled()
    {
        TestScreen screen = TestScreen.create();
        Ui ui = new Ui(screen);
        Probe first = new Probe(true);
        Probe second = new Probe(true);
        screen.events.add(new KeyInputEvent("KEY_QUIT"));
        assertThat(new Form(ui)
                .add(first)
                .add(second)
                .setFocus(second)
                .on("KEY_QUIT", Action.CONFIRM)
                .run())
                .isFalse();
        assertThat(first.isFocus()).isFalse();
        assertThat(second.isFocus()).isTrue();
        assertThat(ui.isQuitting()).isTrue();
        assertThat(new Form(ui).run()).isFalse();
        ui.cancelQuit();
        screen.events.add(new KeyInputEvent("yes"));
        assertThat(new Form(ui)
                .on("yes", Action.CONFIRM)
                .run()).isTrue();
    }

    /* Observe layout, focus and generic keyboard delivery without native drawing. */
    private static class Probe extends Widget<Probe>
    {
        final List<String> keys = new ArrayList<>();
        final List<Boolean> focusHistory = new ArrayList<>();
        final List<Integer> widths = new ArrayList<>();
        int initialisations;
        int draws;

        Probe(boolean focusable)
        {
            setFocusable(focusable).setBounds(1, 1, -1, -1);
        }

        @Override
        public void init()
        {
            initialisations++;
        }

        @Override
        public void draw()
        {
            draws++;
            focusHistory.add(isFocus());
            widths.add(getRealwidth());
        }

        @Override
        public Action key(KeyInputEvent event)
        {
            keys.add(event.key());
            return Action.NOP;
        }
    }
}
