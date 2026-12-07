package com.cowlark.wordgrinder.app;

import com.cowlark.wordgrinder.nativeinterface.System;
import com.cowlark.wordgrinder.ui.Command;
import com.cowlark.wordgrinder.ui.VoidAction;
import com.cowlark.wordgrinder.utils.Injector;

public class TerminateProgramAction implements VoidAction
{
    /* Use the runtime backend to terminate the process. */
    private final com.cowlark.wordgrinder.nativeinterface.System system;

    @Injector.Inject
    public TerminateProgramAction(System system)
    {
        this.system = system;
    }

    @Override
    @Command
    public void execute()
    {
        system.exit(0);
    }
}
