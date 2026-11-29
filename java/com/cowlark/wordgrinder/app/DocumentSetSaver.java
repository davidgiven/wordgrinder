/* © 2008 David Given.
 * WordGrinder is licensed under the MIT open source licence. See the COPYING
 * file in this distribution for the full text.
 */
package com.cowlark.wordgrinder.app;

import com.cowlark.wordgrinder.document.DocumentSet;
import com.cowlark.wordgrinder.fileio.TMagic;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

/** Saves document sets in the UTF-8 streamt format. */
final class DocumentSetSaver
{
    static void save(String filename, DocumentSet set) throws IOException
    {
        /* Write to a different filename so a failure during writing leaves the original intact. */
        Path target = Path.of(filename).toAbsolutePath();
        Path temporary = Files.createTempFile(target.getParent(), ".wordgrinder-", ".new");
        try
        {
            try (var writer = Files.newBufferedWriter(temporary, StandardCharsets.UTF_8))
            {
                writer.write(TMagic.TMAGIC + "\n");
                StreamtEncoder.write(set, writer);
            }

            /* Replace the old file only after the new file has been written and closed. */
            Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING);

            /* TeaVM can return from a failed move without throwing. */
            if (Files.exists(temporary))
                throw new IOException("Could not replace document set " + filename + ".");
        }
        catch (IllegalArgumentException e)
        {
            throw new IOException("Cannot save document set: " + e.getMessage(), e);
        }
        finally
        {
            Files.deleteIfExists(temporary);
        }
    }
}
