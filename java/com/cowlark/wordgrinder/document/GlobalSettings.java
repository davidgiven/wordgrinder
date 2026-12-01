package com.cowlark.wordgrinder.document;

import com.cowlark.wordgrinder.app.debug.DebugGlobalSettings;
import com.cowlark.wordgrinder.app.directories.DirectoriesGlobalSettings;
import com.cowlark.wordgrinder.app.gui.GuiGlobalSettings;
import com.cowlark.wordgrinder.app.lookandfeel.LookAndFeelGlobalSettings;
import com.cowlark.wordgrinder.app.recents.RecentsGlobalSettings;
import com.cowlark.wordgrinder.app.spillchocker.SpillchockerGlobalSettings;
import com.cowlark.wordgrinder.fileio.AtomicFileWriter;
import com.cowlark.wordgrinder.fileio.Dumpable;
import com.cowlark.wordgrinder.fileio.Dumper;
import com.cowlark.wordgrinder.fileio.RemainingDumpables;
import com.cowlark.wordgrinder.fileio.TMagic;
import com.cowlark.wordgrinder.fileio.Undumper;
import java.io.BufferedReader;
import java.io.File;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Map;

public class GlobalSettings
{
    /* Global addon settings depend only on their separate settings libraries. */
    @Dumpable
    public DebugGlobalSettings debug = new DebugGlobalSettings();
    @Dumpable
    public DirectoriesGlobalSettings directories = new DirectoriesGlobalSettings();
    @Dumpable
    public GuiGlobalSettings gui = new GuiGlobalSettings();
    @Dumpable
    public LookAndFeelGlobalSettings lookandfeel = new LookAndFeelGlobalSettings();
    @Dumpable
    public RecentsGlobalSettings recents = new RecentsGlobalSettings();
    @Dumpable
    public SpillchockerGlobalSettings systemdictionary = new SpillchockerGlobalSettings();

    /* Preserve settings which have not yet been given Java definitions. */
    @RemainingDumpables
    public Map<String, String> remaining;

    /**
     * Loads settings from the backend configuration directory, or uses the defaults on first run.
     */
    public static GlobalSettings loadGlobalSettings(String configDirectory) throws IOException
    {
        Path path = Path
                .of(configDirectory)
                .resolve("settings.dat");
        /* Supply the platform default before applying any saved directory overrides. */
        var wrapper = new Wrapper();
        wrapper.globalSettings.directories.templates = DirectoriesGlobalSettings.defaultTemplates(configDirectory);
        if (Files.notExists(path))
            return wrapper.globalSettings;

        /* Accept the wrapper written by Lua and the original unwrapped settings. */
        try (var reader = Files.newBufferedReader(path, StandardCharsets.UTF_8))
        {
            if (!TMagic.TMAGIC.equals(reader.readLine()))
                throw new IOException("Invalid settings file header.");
            StringBuilder metadata = new StringBuilder();
            boolean wrapped = false;
            String line;
            while ((line = reader.readLine()) != null)
            {
                if (line.isEmpty())
                    continue;
                wrapped |= line.startsWith(".globalSettings.");
                metadata
                        .append(line)
                        .append('\n');
            }

            /* Populate a fresh object so partially read settings never become active. */
            var input = new BufferedReader(new StringReader(metadata.toString()));
            var undumper = new Undumper();
            undumper.undump(wrapped ? wrapper : wrapper.globalSettings, input);
            return wrapper.globalSettings;
        }
    }

    /**
     * Saves settings in the same wrapper used by Lua.
     */
    public void saveGlobalSettings(String configDirectory) throws IOException
    {
        /* Create the configuration directory on first use. */
        File directory = new File(configDirectory);
        if (!directory.isDirectory() && !directory.mkdirs() && !directory.isDirectory())
            throw new IOException("Could not create configuration directory " + configDirectory + ".");
        var wrapper = new Wrapper();
        wrapper.globalSettings = this;
        AtomicFileWriter.write(Path
                .of(directory.getPath())
                .resolve("settings.dat"), writer -> {
            writer.write(TMagic.TMAGIC + "\n");
            var output = new PrintWriter(writer);
            new Dumper().dump(wrapper, output);
            if (output.checkError())
                throw new IOException("Could not write settings.");
        });
    }

    private static class Wrapper
    {
        @Dumpable
        public GlobalSettings globalSettings = new GlobalSettings();
    }
}
