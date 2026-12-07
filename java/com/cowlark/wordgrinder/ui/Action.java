package com.cowlark.wordgrinder.ui;

import com.cowlark.wordgrinder.utils.Injector;

/**
 * A word processor operation created through the injector.
 */
public interface Action
{
    static <T extends Action> T of(Class<T> theClass)
    {
        return Injector.create(theClass);
    }

    @SafeVarargs
    static VoidAction of(Class<? extends VoidAction> theClass, Class<? extends VoidAction>... moreClasses)
    {
        VoidAction action = of(theClass);
        for (Class<? extends VoidAction> c : moreClasses)
            action = action.then(c);
        return action;
    }
}
