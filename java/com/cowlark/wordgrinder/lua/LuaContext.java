package com.cowlark.wordgrinder.lua;

import com.cowlark.wordgrinder.nativeinterface.System;
import com.cowlark.wordgrinder.utils.Injector.Inject;
import java.util.List;
import java.util.function.Supplier;
import org.jspecify.annotations.Nullable;
import org.luaj.vm2.Globals;
import org.luaj.vm2.LoadState;
import org.luaj.vm2.LuaError;
import org.luaj.vm2.LuaTable;
import org.luaj.vm2.LuaValue;
import org.luaj.vm2.compiler.LuaC;
import org.luaj.vm2.lib.PackageLib;
import org.luaj.vm2.lib.StringLib;
import org.luaj.vm2.lib.TableLib;
import org.luaj.vm2.lib.jse.JseBaseLib;
import org.luaj.vm2.lib.jse.JseMathLib;

/* Hosts the shared Lua environment for command-line scripts. */
public final class LuaContext
{
    private final System system;
    private @Nullable Globals globals;
    private Supplier<LuaTable> commands = LuaTable::new;

    @Inject
    public LuaContext(System system)
    {
        this.system = system;
    }

    /* Install the application's generated command table when Lua starts. */
    public void registerCommands(Supplier<LuaTable> commands)
    {
        this.commands = commands;
        if (globals != null)
            globals.set("Cmd", commands.get());
    }

    /* Initialise Lua on first use so other command-line modes and the editor avoid setup. */
    private Globals globals()
    {
        if (globals != null)
            return globals;

        /* Install the Lua libraries supported by the TeaVM C runtime and the loader. */
        Globals globals = new Globals();
        globals.load(new JseBaseLib());
        globals.load(new PackageLib());
        globals.load(new TableLib());
        globals.load(new StringLib());
        globals.load(new JseMathLib());
        LuaOsLibrary.install(globals, system);
        LoadState.install(globals);
        LuaC.install(globals);
        globals.set("Cmd", commands.get());
        return this.globals = globals;
    }

    /* Load a named file and report whether the script already called the exit binding. */
    public boolean runFile(String filename, List<String> arguments)
    {
        try
        {
            invoke(globals().loadfile(filename), arguments);
            return false;
        }
        catch (LuaError e)
        {
            throw new IllegalArgumentException(e.getMessage(), e);
        }
    }

    /* Run a named inline chunk and report whether it already called the exit binding. */
    public boolean runCode(String code, List<String> arguments)
    {
        try
        {
            invoke(globals().load(code, "--exec"), arguments);
            return false;
        }
        catch (LuaError e)
        {
            throw new IllegalArgumentException(e.getMessage(), e);
        }
    }

    /* Supply the remaining command-line arguments as Lua varargs. */
    private void invoke(LuaValue chunk, List<String> arguments)
    {
        LuaValue[] values = arguments.stream().map(LuaValue::valueOf).toArray(LuaValue[]::new);
        chunk.invoke(LuaValue.varargsOf(values));
    }
}
