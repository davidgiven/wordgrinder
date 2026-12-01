package com.cowlark.wordgrinder.ui;

import static org.assertj.core.api.Assertions.assertThat;

import com.cowlark.wordgrinder.eventbus.ChangedEvent;
import com.cowlark.wordgrinder.eventbus.EventBus;
import com.cowlark.wordgrinder.eventbus.RedrawEvent;
import com.cowlark.wordgrinder.nativeinterface.Screen.KeyInputEvent;
import com.cowlark.wordgrinder.utils.Injector;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.junit.Test;

public class MenuTreeTest
{
    /* An activation can open a submenu returned by an action. */
    @Test
    public void activatesInjectedTreeAndOpensReturnedSubmenu()
    {
        Fixture fixture = new Fixture();
        Menu child = new Menu("Child", List.of(
                Menu.Item
                        .builder("run", "Run")
                        .setKey("R")
                        .setAction(() -> new Action.ActionResult("child"))
                        .build()));
        VoidAction open = () -> new Action.ActionResult(child);
        Menu root = new Menu("Root",
                Menu.Item
                        .builder("open", "Open")
                        .setKey("O")
                        .setAccelerator("O")
                        .setAction(open)
                        .build());

        /* Visit the returned submenu, go back, then run its first command on the second visit. */
        fixture.keys("o", "KEY_LEFT", "o", "KEY_RETURN");
        fixture.activate(root);
        assertThat(fixture.messages).containsExactly("child");
        assertThat(fixture.repaints).isEqualTo(1);
        assertThat(fixture.redraws).isEqualTo(1);
        assertThat(fixture.tree.lookupAccelerator(root, fixture.settings, "KEY_O",
                fixture::repaint, fixture.messages::add))
                .isSameAs(open);
    }

    /* Update both directions and preserve a deliberate unbinding across activations. */
    @Test
    public void changesDocumentAcceleratorsWithoutRestoringRemovedDefaults()
    {
        Fixture fixture = new Fixture();
        VoidAction action = () -> Action.ActionResult.SUCCEEDED;
        Menu root = new Menu("Root",
                Menu.Item
                        .builder("run", "Run")
                        .setKey("R")
                        .setAccelerator("^R")
                        .setAction(action)
                        .build());

        /* Bind a new key and verify the old key no longer resolves. */
        fixture.keys("KEY_^V", "KEY_^B", "KEY_ESCAPE");
        fixture.activate(root);
        assertThat(fixture.settings.accelerators).isEqualTo(Map.of("^B", "run", "run", "^B"));
        assertThat(fixture.changes).isEqualTo(1);
        assertThat(fixture.tree.lookupAccelerator(root, fixture.settings, "KEY_^B",
                fixture::repaint, fixture.messages::add))
                .isSameAs(action);

        /* Remove the final binding and verify that neither key is active. */
        fixture.keys("KEY_^X", "KEY_ESCAPE");
        fixture.activate(root);
        assertThat(fixture.settings.accelerators).isEmpty();
        assertThat(fixture.tree.lookupAccelerator(root, fixture.settings, "KEY_^R",
                fixture::repaint, fixture.messages::add))
                .isNull();
        assertThat(fixture.redraws).isEqualTo(2);
        assertThat(fixture.changes).isEqualTo(2);
    }

    /* Supply an in-memory display and observe the immediate and deferred redraw paths. */
    private static class Fixture
    {
        final TestScreen screen = TestScreen.create();
        final EventBus bus = new EventBus();
        final MenuSettings settings = new MenuSettings();
        final List<String> messages = new ArrayList<>();
        final MenuTree tree;
        int repaints;
        int redraws;
        int changes;

        Fixture()
        {
            /* Inject the menu tree with the same collaborators its caller owns. */
            Injector.resetForTesting();
            Injector.bindInstance(Ui.class, new Ui(screen));
            Injector.bindInstance(EventBus.class, bus);
            tree = Injector.create(MenuTree.class);

            /* Record queued redraws and edits to accelerator bindings. */
            bus.addEventListener(RedrawEvent.class, event -> redraws++);
            bus.addEventListener(ChangedEvent.class, event -> changes++);
        }

        void keys(String... keys)
        {
            for (String key : keys)
                screen.events.add(new KeyInputEvent(key));
        }

        void activate(Menu menu)
        {
            tree.activate(menu, settings, this::repaint, messages::add);
        }

        void repaint()
        {
            repaints++;
        }
    }
}
