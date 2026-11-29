package com.cowlark.wordgrinder.ui;

import static org.assertj.core.api.Assertions.assertThat;
import static com.cowlark.wordgrinder.ui.Action.ActionResult.SUCCEEDED;

import com.cowlark.wordgrinder.ui.Action.ActionResult;
import com.cowlark.wordgrinder.utils.Injector;
import com.cowlark.wordgrinder.utils.Injector.Inject;
import java.util.ArrayList;
import java.util.List;
import org.junit.Test;

public class ActionTest
{
    /* Resolve a typed action and its dependencies from the shared injector. */
    @Test
    public void resolvesActionAndAcceptsExecutionParameters()
    {
        Trace trace = prepare(SUCCEEDED);
        CoordinateAction action = Action.of(CoordinateAction.class);
        assertThat(Injector.create(CoordinateAction.class)).isSameAs(action);
        assertThat(trace.calls).isEmpty();
        assertThat(action.execute(3, 7)).isSameAs(SUCCEEDED);
        assertThat(trace.calls).containsExactly("3,7");
    }

    /* Execute chained actions in order after each preceding action succeeds. */
    @Test
    public void runsSuccessfulChainInOrder()
    {
        Trace trace = prepare(SUCCEEDED);
        VoidAction action = Action.of(RecordAction.class).then(ResultAction.class).then(RecordAction.class);
        assertThat(action.execute()).isSameAs(SUCCEEDED);
        assertThat(trace.calls).containsExactly("record", "result", "record");
    }

    /* Preserve failure messages and submenu results without executing the rest of the chain. */
    @Test
    public void stopsOnFailureOrSubmenu()
    {
        for (ActionResult result : List.of(new ActionResult("Could not finish"),
                new ActionResult(new Menu("Child", List.of()))))
        {
            Trace trace = prepare(result);
            VoidAction action = Action.of(ResultAction.class).then(RecordAction.class);
            assertThat(action.execute()).isSameAs(result);
            assertThat(trace.calls).containsExactly("result");
        }
    }

    /* Start each scenario with fresh dependencies and action instances. */
    private static Trace prepare(ActionResult result)
    {
        Injector.resetForTesting();
        Trace trace = Injector.create(Trace.class);
        trace.result = result;
        return trace;
    }

    /* Supply a shared execution log and a configurable result. */
    public static class Trace
    {
        final List<String> calls = new ArrayList<>();
        ActionResult result = SUCCEEDED;
    }

    /* Record parameters passed to a typed action at execution time. */
    public static class CoordinateAction implements Action
    {
        private final Trace trace;

        @Inject
        public CoordinateAction(Trace trace)
        {
            this.trace = trace;
        }

        public ActionResult execute(int x, int y)
        {
            trace.calls.add(x + "," + y);
            return SUCCEEDED;
        }
    }

    /* Record an action that always succeeds. */
    public static class RecordAction implements VoidAction
    {
        private final Trace trace;

        @Inject
        public RecordAction(Trace trace)
        {
            this.trace = trace;
        }

        @Override
        public ActionResult execute()
        {
            trace.calls.add("record");
            return SUCCEEDED;
        }
    }

    /* Record an action that returns the configured result. */
    public static class ResultAction implements VoidAction
    {
        private final Trace trace;

        @Inject
        public ResultAction(Trace trace)
        {
            this.trace = trace;
        }

        @Override
        public ActionResult execute()
        {
            trace.calls.add("result");
            return trace.result;
        }
    }
}
