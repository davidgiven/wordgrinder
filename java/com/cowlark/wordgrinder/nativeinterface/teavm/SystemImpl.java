package com.cowlark.wordgrinder.nativeinterface.teavm;

import com.cowlark.wordgrinder.nativeinterface.System;
import org.jspecify.annotations.Nullable;
import org.teavm.interop.Address;
import org.teavm.interop.Import;
import org.teavm.interop.c.Include;
import java.io.IOException;
import java.io.OutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.Objects;

/**
 * Supplies application paths and process control through the C runtime.
 */
@Include(value = "stdlib.h", isSystem = true)
public final class SystemImpl implements System
{
    /* Standard error is file descriptor 2 on POSIX and MinGW. */
    private static final int STDERR_FILENO = 2;

    /* TeaVM maps this bridge directly to the C runtime. */
    @Import(name = "exit")
    private static native void exitNative(int status);

    /* Environment values remain owned by the C runtime. */
    @Import(name = "getenv")
    private static native @Nullable Address getenvNative(Address name);

    /* The platform bridge discovers and exposes the Windows executable path. */
    @Include("system.h")
    @Import(name = "wg_system_get_executable_path")
    private static native @Nullable Address getExecutablePathNative();

    /* Bypass TeaVM's shared console sink using the C runtime's file descriptor API. */
    @Include(value = "unistd.h", isSystem = true)
    @Import(name = "write")
    private static native int writeNative(int descriptor, Address bytes, int length);

    /* Install a Java error stream backed by the native standard error stream.
     * Turns out that by default, teavm sends System.err to stdout. */
    public static void redirectStandardError()
    {
        java.lang.System.setErr(new PrintStream(new OutputStream()
        {
            @Override
            public void write(int value) throws IOException
            {
                write(new byte[]{(byte) value}, 0, 1);
            }

            @Override
            public void write(byte[] bytes, int offset, int length) throws IOException
            {
                Objects.checkFromIndexSize(offset, length, bytes.length);

                /* Finish short writes and keep the buffer alive across each native call. */
                while (length > 0)
                {
                    int written = writeNative(STDERR_FILENO,
                            Address
                                    .ofData(bytes)
                                    .add(offset),
                            length);
                    Address.pin(bytes);
                    if (written <= 0)
                        throw new IOException("Could not write to standard error.");
                    offset += written;
                    length -= written;
                }
            }
        }, true, StandardCharsets.UTF_8));
    }

    /* Copy the environment value before releasing only the temporary variable name. */
    private static @Nullable String getenv(String name)
    {
        try (CString cstring = new CString(name))
        {
            return CString.fromC(getenvNative(cstring.getAddress()));
        }
    }

    /* Match main.lua's HOME, USERPROFILE and relative-directory fallback order. */
    @Override
    public String getConfigDirectory()
    {
        String home = getenv("HOME");
        if (home == null)
            home = getenv("USERPROFILE");
        if (home == null)
            home = ".";
        return home + "/.wordgrinder";
    }

    /* Copy the path from the native bridge's persistent buffer. */
    @Override
    public @Nullable String getExecutablePath()
    {
        return CString.fromC(getExecutablePathNative());
    }

    /* Keep the native import behind the injected interface. */
    @Override
    public void exit(int status)
    {
        exitNative(status);
    }
}
