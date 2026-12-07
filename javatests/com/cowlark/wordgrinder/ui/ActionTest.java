package com.cowlark.wordgrinder.ui;

import com.cowlark.wordgrinder.utils.Injector;
import com.cowlark.wordgrinder.utils.Injector.Inject;
import org.jspecify.annotations.Nullable;
import org.junit.Test;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

public class ActionTest
{
    /* Start each scenario with fresh dependencies and action instances. */
    private static Trace prepare(@Nullable FailedActionException failure)
    {
        Injector.resetForTesting();
        Trace trace = Injector.create(Trace.class);
        trace.failure = failure;
        return trace;
    }

    /* Resolve a typed action and its dependencies from the shared injector. */
    @Test
    public void resolvesActionAndAcceptsExecutionParameters()
    {
        Trace trace = prepare(null);
        CoordinateAction action = Action.of(CoordinateAction.class);
        assertThat(Injector.create(CoordinateAction.class)).isSameAs(action);
        assertThat(trace.calls).isEmpty();
        assertThat(action.execute(3, 7)).isEqualTo(10);
        assertThat(trace.calls).containsExactly("3,7");
    }

    /* Execute chained actions in order after each preceding action succeeds. */
    @Test
    public void runsSuccessfulChainInOrder() throws FailedActionException
    {
        Trace trace = prepare(null);
        VoidAction action = Action.of(RecordAction.class, ResultAction.class, RecordAction.class);
        action.execute();
        assertThat(trace.calls).containsExactly("record", "result", "record");
    }

    /* Propagate the original exception and skip the remainder of the chain. */
    @Test
    public void stopsOnFailure()
    {
        for (FailedActionException failure : List.of(new FailedActionException(),
                new FailedActionException("Could not finish")))
        {
            Trace trace = prepare(failure);
            VoidAction action = Action.of(ResultAction.class, RecordAction.class);
            assertThat(catchThrowable(action::execute)).isSameAs(failure);
            assertThat(trace.calls).containsExactly("result");
        }
    }

    /* Supply a shared execution log and a configurable failure. */
    public static class Trace
    {
        final List<String> calls = new ArrayList<>();
        @Nullable FailedActionException failure;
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

        @Command
        public int execute(int x, int y)
        {
            trace.calls.add(x + "," + y);
            return x + y;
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
        @Command
        public void execute()
        {
            trace.calls.add("record");
        }
    }

    /* Record an action that can throw a configured failure. */
    public static class ResultAction implements VoidAction
    {
        private final Trace trace;

        @Inject
        public ResultAction(Trace trace)
        {
            this.trace = trace;
        }

        @Override
        @Command
        public void execute() throws FailedActionException
        {
            trace.calls.add("result");
            if (trace.failure != null)
                throw trace.failure;
        }
    }
}
