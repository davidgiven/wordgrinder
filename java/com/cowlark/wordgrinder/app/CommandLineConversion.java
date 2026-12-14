/* © 2013 David Given.
 * WordGrinder is licensed under the MIT open source licence. See licenses/COPYING.WordGrinder.
 */
package com.cowlark.wordgrinder.app;

import com.cowlark.wordgrinder.BuildInfo;
import com.cowlark.wordgrinder.app.ImportExportActions.Format;
import com.cowlark.wordgrinder.document.Document;
import com.cowlark.wordgrinder.document.DocumentSet;
import com.cowlark.wordgrinder.document.DocumentStyle;
import com.cowlark.wordgrinder.fileio.DocumentSetLoader;
import com.cowlark.wordgrinder.fileio.DocumentSetSaver;
import com.cowlark.wordgrinder.settings.GlobalSettings;
import com.cowlark.wordgrinder.utils.CommandLineException;
import com.google.common.collect.ImmutableMap;
import org.jspecify.annotations.Nullable;
import java.io.IOException;
import java.nio.file.InvalidPathException;
import java.nio.file.Path;
import java.util.Locale;

import static java.lang.Math.max;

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
        Filename input = Filename.parse(source);
        Filename output = Filename.parse(destination);
        if (output.document() != null)
            throw new CommandLineException("you cannot specify a document name for the output file");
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
            if (ds.getFileFormat() > BuildInfo.FILE_FORMAT)
                throw new CommandLineException("This document belongs to a newer version of WordGrinder.");
            FileActions.upgradeDocumentSet(ds);
            if (input.document() != null)
            {
                ds.setCurrentDocument(ds
                        .findDocument(input.document())
                        .orElseThrow(() -> new CommandLineException("no such document '" + input.document() + "'")));
            }
        }
        else
        {
            Document document = importer.read(input.path());
            String name = input.document() == null ? input
                    .path()
                    .getFileName()
                    .toString() : input.document();
            ds = new DocumentSet();
            ds.removeDocument(ds.getCurrentDocument());
            ds.setCurrentDocument(ds.addDocument(name, document));
        }

        /* Preserve the whole set for .wg output and export only the selected document otherwise. */
        if (exporter == null)
        {
            ds.setFilename(output
                    .path()
                    .toString());
            DocumentSetSaver.save(ds.getFilename(), ds);
        }
        else
        {
            ImmutableMap<String, DocumentStyle> styles = DocumentStyles.create(settings.lookandfeel.denseparagraphs);
            exporter.write(output.path(), ds, ds.getCurrentDocument(), () -> styles);
        }
    }

    /* Use the same extensions and converters as the menus. */
    private static Format format(String extension, boolean importing)
    {
        for (Format format : Format.values())
            if (extension.equals(format.extension) && (!importing || format.importer != null))
                return format;
        throw new CommandLineException("don't know how to " + (importing ? "import" : "export")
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
            int leaf = max(filename.lastIndexOf('/'), filename.lastIndexOf('\\'));
            int dot = filename.lastIndexOf('.');
            if (dot <= leaf || dot == filename.length() - 1)
                throw new CommandLineException("unable to parse filename '" + argument + "'");

            /* Report invalid platform paths as command-line errors. */
            try
            {
                return new Filename(Path.of(filename), filename.substring(dot).toLowerCase(Locale.ROOT), document);
            }
            catch (InvalidPathException e)
            {
                throw new CommandLineException(e.getMessage(), e);
            }
        }
    }
}
