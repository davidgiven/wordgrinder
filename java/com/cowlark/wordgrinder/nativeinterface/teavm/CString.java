package com.cowlark.wordgrinder.nativeinterface.teavm;

import org.jspecify.annotations.Nullable;
import org.teavm.backend.c.runtime.Memory;
import org.teavm.interop.Address;
import org.teavm.interop.Strings;
import java.nio.charset.StandardCharsets;

/**
 * Owns a null-terminated UTF-8 string allocated in native memory.
 */
final class CString implements AutoCloseable
{
    /* Keep the allocation alive until the native call has finished. */
    private final Address address;

    CString(String string)
    {
        /* Encode in Java to preserve supplementary characters on every platform. */
        byte[] encoded = string.getBytes(StandardCharsets.UTF_8);
        address = Memory.malloc(encoded.length + 1);
        if (address == null)
            throw new OutOfMemoryError();

        /* Copy the entire string, including any embedded NUL, before terminating it. */
        Memory.memcpy(address, Address.ofData(encoded), encoded.length);
        Address.pin(encoded);
        address
                .add(encoded.length)
                .putByte((byte) 0);
    }

    /**
     * Copies a string supplied in the C runtime's encoding, or returns null for a null pointer.
     */
    public static @Nullable String fromC(@Nullable Address address)
    {
        if (address == null)
            return null;
        return Strings.fromC(address);
    }

    /* Release the C allocation when leaving the owning resource scope. */
    @Override
    public void close()
    {
        Memory.free(address);
    }

    /**
     * Returns the pointer while this resource is open.
     */
    public Address getAddress()
    {
        return address;
    }
}
