package com.cowlark.wordgrinder.fileio;

import java.io.IOException;
import java.io.Writer;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/** Writes a UTF-8 file before replacing its destination. */
public final class AtomicFileWriter
{
    private AtomicFileWriter()
    {
    }

    @FunctionalInterface
    public interface Contents
    {
        void write(Writer writer) throws IOException;
    }

    public static void write(Path path, Contents contents) throws IOException
    {
        /* Write to a different filename so a failure during writing leaves the original intact. */
        Path target = path.toAbsolutePath();
        Path temporary = Files.createTempFile(target.getParent(), ".wordgrinder-", ".new");
        try
        {
            try (var writer = Files.newBufferedWriter(temporary, StandardCharsets.UTF_8))
            {
                contents.write(writer);
            }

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
}
