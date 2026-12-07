/* © 2013 David Given.
 * WordGrinder is licensed under the MIT open source licence. See licenses/COPYING.WordGrinder.
 */
package com.cowlark.wordgrinder.app;

import com.cowlark.wordgrinder.BuildInfo;
import com.cowlark.wordgrinder.app.ImportExportActions.Format;
import com.cowlark.wordgrinder.document.DocumentSet;
import com.cowlark.wordgrinder.document.GlobalSettings;
import com.cowlark.wordgrinder.fileio.DocumentSetLoader;
import com.cowlark.wordgrinder.fileio.DocumentSetSaver;
import org.jspecify.annotations.Nullable;
import java.io.IOException;
import java.nio.file.Path;
import java.util.Locale;

/**
 * Converts files without starting the editor, following cli.lua.
 */
public final class CommandLineConversion
{
    private CommandLineConversion()
    {
    }

    public static void convert(String source, String destination, GlobalSettings settings) throws IOException
    {
        /* Validate both filenames and formats before reading or replacing a file. */
        var input = Filename.parse(source);
        var output = Filename.parse(destination);
        if (output.document() != null)
            throw new IllegalArgumentException("you cannot specify a document name for the output file");
        Format importer = input
                .extension()
                .equals(".wg") ? null : format(input.extension(), true);
        Format exporter = output
                .extension()
                .equals(".wg") ? null : format(output.extension(), false);

        /* A document suffix selects a document in a WordGrinder set, or names the imported document. */
        DocumentSet ds;
        if (importer == null)
        {
            ds = DocumentSetLoader.load(input
                    .path()
                    .toString());
            if (ds.fileFormat > BuildInfo.FILE_FORMAT)
                throw new IOException("This document belongs to a newer version of WordGrinder.");
            FileIO.upgradeDocumentSet(ds);
            if (input.document() != null)
            {
                var selected = ds.documents
                        .stream()
                        .filter(document -> input
                                .document()
                                .equals(document.name))
                        .findFirst();
                if (selected.isEmpty())
                    throw new IllegalArgumentException("no such document '" + input.document() + "'");
                ds.current = selected.get();
            }
        }
        else
        {
            var document = importer.read(input.path());
            document.name = input.document() == null ? input
                    .path()
                    .getFileName()
                    .toString() : input.document();
            ds = new DocumentSet();
            ds.documents.set(0, document);
            ds.current = document;
        }

        /* Preserve the whole set for .wg output and export only the selected document otherwise. */
        if (exporter == null)
        {
            ds.name = output
                    .path()
                    .toString();
            DocumentSetSaver.save(ds.name, ds);
        }
        else
        {
            var styles = WordProcessor.createDocumentStyles(settings.lookandfeel.denseparagraphs);
            exporter.write(output.path(), ds, ds.current, () -> styles);
        }
    }

    /* Use the same extensions and converters as the menus. */
    private static Format format(String extension, boolean importing)
    {
        for (Format format : Format.values())
            if (extension.equals(format.extension) && (!importing || format.importer != null))
                return format;
        throw new IllegalArgumentException("don't know how to " + (importing ? "import" : "export")
                + " extension '" + extension.substring(1) + "'");
    }

    private record Filename(Path path, String extension, @Nullable String document)
    {
        /* The drive-letter colon is part of a Windows path, and dots in a document name stay intact. */
        static Filename parse(String argument)
        {
            int separator = argument.indexOf(':', argument.matches("^[A-Za-z]:.*") ? 2 : 0);
            String filename = separator < 0 ? argument : argument.substring(0, separator);
            String document = separator < 0 ? null : argument.substring(separator + 1);
            int leaf = Math.max(filename.lastIndexOf('/'), filename.lastIndexOf('\\'));
            int dot = filename.lastIndexOf('.');
            if (dot <= leaf || dot == filename.length() - 1)
                throw new IllegalArgumentException("unable to parse filename '" + argument + "'");
            return new Filename(Path.of(filename),
                    filename
                            .substring(dot)
                            .toLowerCase(Locale.ROOT),
                    document);
        }
    }
}
