package com.cowlark.wordgrinder.ui;

@FunctionalInterface
public interface VoidAction extends Action
{
    @Command
    void execute() throws FailedActionException;

    default <T extends VoidAction> VoidAction then(Class<T> theClass)
    {
        T nextAction = Action.of(theClass);
        return () -> {
            execute();
            nextAction.execute();
        };
    }
}
