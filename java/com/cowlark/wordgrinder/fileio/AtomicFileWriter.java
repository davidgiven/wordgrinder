package com.cowlark.wordgrinder.fileio;

import java.io.BufferedWriter;
import java.io.IOException;
import java.io.OutputStream;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/**
 * Writes a file before replacing its destination.
 */
public final class AtomicFileWriter
{
    private AtomicFileWriter()
    {
    }

    public static void write(Path path, Contents contents) throws IOException
    {
        replace(path, temporary -> {
            try (BufferedWriter writer = Files.newBufferedWriter(temporary, StandardCharsets.UTF_8))
            {
                contents.write(writer);
            }
        });
    }

    /* Write a binary format using the same replacement rules as UTF-8 text. */
    public static void writeBytes(Path path, Bytes contents) throws IOException
    {
        replace(path, temporary -> {
            try (OutputStream output = Files.newOutputStream(temporary))
            {
                contents.write(output);
            }
        });
    }

    private static void replace(Path path, TemporaryFile contents) throws IOException
    {
        /* Write to a different filename so a failure during writing leaves the original intact. */
        Path target = path.toAbsolutePath();
        Path temporary = Files.createTempFile(target.getParent(), ".wordgrinder-", ".new");
        try
        {
            contents.write(temporary);

            /* Replace the old file only after the new file has been written and closed. */
            Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING);

            /* TeaVM can return from a failed move without throwing. */
            if (Files.exists(temporary))
                throw new IOException("Could not replace " + path + ".");
        }
        finally
        {
            Files.deleteIfExists(temporary);
        }
    }

    @FunctionalInterface
    public interface Contents
    {
        void write(Writer writer) throws IOException;
    }

    @FunctionalInterface
    public interface Bytes
    {
        void write(OutputStream output) throws IOException;
    }

    @FunctionalInterface
    private interface TemporaryFile
    {
        void write(Path path) throws IOException;
    }
}
