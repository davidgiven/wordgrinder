/* © 2020 David Given.
 * WordGrinder is licensed under the MIT open source licence. See COPYING.
 */
package com.cowlark.wordgrinder.tools;

import com.cowlark.wordgrinder.document.Document;
import com.cowlark.wordgrinder.document.DocumentSet;
import com.cowlark.wordgrinder.fileio.DocumentSetLoader;
import com.cowlark.wordgrinder.fileio.DocumentSetSaver;
import com.cowlark.wordgrinder.nativeinterface.Display;
import com.cowlark.wordgrinder.nativeinterface.Screen;
import com.cowlark.wordgrinder.nativeinterface.teavm.DisplayImpl;
import com.cowlark.wordgrinder.nativeinterface.teavm.ScreenImpl;
import com.cowlark.wordgrinder.nativeinterface.teavm.SystemImpl;
import com.cowlark.wordgrinder.utils.CommandLineException;
import com.cowlark.wordgrinder.utils.Injector;
import java.io.IOException;
import java.util.List;

/* Concatenate all subdocuments of a WordGrinder file into one called 'all'. */
public final class Concat
{
    private Concat()
    {
    }

    public static void main(String[] args)
    {
        SystemImpl.redirectStandardError();

        /* Supply the document model's rendering collaborators without starting the display. */
        Display display = new DisplayImpl();
        Injector.bindInstance(Display.class, display);
        Injector.bindInstance(Screen.class, new ScreenImpl(display));

        /* Report command-line errors to stderr and return a failing status to the shell. */
        try
        {
            run(args);
        }
        catch (CommandLineException e)
        {
            System.err.println(e.getMessage());
            new SystemImpl().exit(1);
        }
    }

    private static void run(String[] args)
    {
        /* Take the input and output paths from the first two arguments, as in concat.lua. */
        if (args.length < 2)
            throw new CommandLineException("Syntax: concat <inputfile.wg> <outputfile.wg>");

        /* Read the complete set before changing any documents or touching the destination. */
        String input = args[0];
        String output = args[1];
        System.out.println("Loading " + input);
        DocumentSet set;
        try
        {
            set = DocumentSetLoader.load(input);
        }
        catch (IOException e)
        {
            throw new CommandLineException("Failed to load document: " + e.getMessage(), e);
        }
        if (set
                .findDocument("all")
                .isPresent())
            throw new CommandLineException("The input file already has a subdocument called 'all'.");

        /* Keep the set's metadata and select its sole replacement document. */
        List<Document> originals = List.copyOf(set.getDocuments());
        Document all = set.addDocument("all");
        set.setCurrentDocument(all);
        set.setFilename(output);

        /* Append paragraphs in document order after the new document's initial blank paragraph. */
        for (Document document : originals)
        {
            all.addParagraphs(document.getParagraphs());
            set.removeDocument(document);
        }
        all.recountWords();

        /* Write the result with the normal atomic document-set saver. */
        System.out.println("Writing " + output);
        try
        {
            DocumentSetSaver.save(output, set);
        }
        catch (IOException e)
        {
            throw new CommandLineException("Failed to save new document: " + e.getMessage(), e);
        }
    }
}
