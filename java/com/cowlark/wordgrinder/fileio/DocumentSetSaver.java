/* © 2008 David Given.
 * WordGrinder is licensed under the MIT open source licence. See the COPYING
 * file in this distribution for the full text.
 */
package com.cowlark.wordgrinder.fileio;

import com.cowlark.wordgrinder.document.DocumentSet;
import java.io.IOException;
import java.nio.file.Path;

/**
 * Saves document sets in the UTF-8 streamt format.
 */
public final class DocumentSetSaver
{
    public static void save(String filename, DocumentSet ds) throws IOException
    {
        /* Write the v3 header before the streamt metadata and text. */
        try
        {
            AtomicFileWriter.write(Path.of(filename), writer -> {
                writer.write(TMagic.TMAGIC + "\n");
                StreamtEncoder.write(ds, writer, true);
            });
        }
        catch (IllegalArgumentException e)
        {
            throw new IOException("Cannot save document set: " + e.getMessage(), e);
        }
    }
}
