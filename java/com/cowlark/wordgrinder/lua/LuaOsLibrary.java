package com.cowlark.wordgrinder.lua;

import com.cowlark.wordgrinder.nativeinterface.System;
import org.luaj.vm2.Globals;
import org.luaj.vm2.LuaTable;
import org.luaj.vm2.LuaValue;
import org.luaj.vm2.lib.OneArgFunction;

/* Exposes process exit through WordGrinder's runtime backend. */
final class LuaOsLibrary extends OneArgFunction
{
    private final System system;

    LuaOsLibrary(System system)
    {
        this.system = system;
    }

    /* Publish the same table as a global and as a loaded Lua module. */
    static void install(Globals globals, System system)
    {
        LuaTable os = new LuaTable();
        os.set("exit", new LuaOsLibrary(system));
        globals.set("os", os);
        globals.get("package").get("loaded").set("os", os);
    }

    @Override
    public LuaValue call(LuaValue status)
    {
        /* Accept Lua's optional integer status and boolean success flag. */
        int code = status.isboolean() ? (status.toboolean() ? 0 : 1) : status.optint(0);
        system.exit(code);

        /* Stop the chunk even when an injected backend returns from exit. */
        throw new Error("emergency stop");
    }
}
