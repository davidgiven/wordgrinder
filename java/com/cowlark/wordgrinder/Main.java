package com.cowlark.wordgrinder;

import com.cowlark.wordgrinder.app.CommandLineConversion;
import com.cowlark.wordgrinder.app.Commands;
import com.cowlark.wordgrinder.app.WordProcessor;
import com.cowlark.wordgrinder.app.impl.WordProcessorImpl;
import com.cowlark.wordgrinder.lua.LuaContext;
import com.cowlark.wordgrinder.nativeinterface.Clipboard;
import com.cowlark.wordgrinder.nativeinterface.Display;
import com.cowlark.wordgrinder.nativeinterface.Screen;
import com.cowlark.wordgrinder.nativeinterface.System;
import com.cowlark.wordgrinder.nativeinterface.teavm.ClipboardImpl;
import com.cowlark.wordgrinder.nativeinterface.teavm.DisplayImpl;
import com.cowlark.wordgrinder.nativeinterface.teavm.ScreenImpl;
import com.cowlark.wordgrinder.nativeinterface.teavm.SystemImpl;
import com.cowlark.wordgrinder.settings.GlobalSettings;
import com.cowlark.wordgrinder.utils.ArgumentParser;
import com.cowlark.wordgrinder.utils.Injector;
import com.cowlark.wordgrinder.utils.Injector.Inject;
import com.google.common.collect.ImmutableList;
import org.jspecify.annotations.Nullable;
import java.io.IOException;
import java.nio.file.Path;

import static java.lang.System.err;

public class Main
{
    /* Keep backend selection separate from application execution. */
    private final Screen screen;
    private final System system;
    private final LuaContext lua;

    /* Retain configuration overrides and command-line exit state. */
    private @Nullable String configFile = null;
    private boolean exitRequested;
    private @Nullable String startupFilename = null;
    private boolean openRecent;
    private boolean noUnicode;

    /* Receive the selected backend and defer editor construction until startup. */
    @Inject
    public Main(Screen screen, System system, LuaContext lua)
    {
        this.screen = screen;
        this.system = system;
        this.lua = lua;
        lua.registerCommands(Commands::luaBindings);
    }

    /* The entry point chooses the backend; application logic receives its interface. */
    public static void main(String[] args) throws IOException
    {
        Display display = new DisplayImpl();
        Injector.bindInstance(Clipboard.class, new ClipboardImpl());
        Injector.bindInstance(Display.class, display);
        Injector.bindInstance(Screen.class, new ScreenImpl(display));
        System system = new SystemImpl();
        Injector.bindInstance(System.class, system);
        Injector.bindInstance(LuaContext.class, new LuaContext(system));
        Injector
                .create(Main.class)
                .run(args);
    }

    /* Compose the editor after the backend and global settings have been bound. */

    /* Show the settings file selected so far without opening it. */
    private int doHelp(ImmutableList<String> args)
    {
        err.print("WordGrinder version " + BuildInfo.VERSION + " © 2007-2020 David Given\n");
        err.print("""
                Syntax: wordgrinder [<options...>] [<filename>]
                Options:
                   -h    --help                Displays this message.
                         --lua file.lua        Loads and executes file.lua and then exits
                                               (remaining arguments are passed to the script)
                         --exec 'lua code'     Loads and executes the supplied code and then exits
                                               (remaining arguments are passed to the script)
                   -c    --convert src dest    Converts from one file format to another
                         --config file         Reads and saves settings in this file
                   -r    --recent              Automatically load the most recently used file
                   -8    --no-unicode          Use ISO-8859-1 characters only
                         --no-ncurses-colour   Don't use colours on the terminal
                
                Only one filename may be specified, which is the name of a WordGrinder
                file to load on startup. If not given, you get a blank document instead.
                
                To convert documents, use --convert. The file type is autodetected from the
                extension. To specify a document name, use :name as a suffix. e.g.:
                
                    wordgrinder --convert filename.wg:"Chapter 1" chapter1.odt
                
                The settings file for this invocation is:
                
                """ + "    " + (configFile == null ? system.getConfigDirectory() + "/settings.dat" : configFile)
                + "\n\n");
        requestExit();
        return args.size();
    }

    /* Exit callbacks also stop startup when an injected System returns from exit(). */
    private void requestExit()
    {
        exitRequested = true;
        system.exit(0);
    }

    /* Run a script file before starting the editor, passing through the remaining arguments. */
    private int doLua(ImmutableList<String> args)
    {
        requireArguments(args, 1, "--lua must have an argument");
        prepareScripting();
        finishScript(lua.runFile(args.getFirst(), args.subList(1, args.size())));
        return args.size();
    }

    /* Run an inline Lua chunk with the same argument convention as a script file. */
    private int doExec(ImmutableList<String> args)
    {
        requireArguments(args, 1, "--exec must have an argument");
        prepareScripting();
        finishScript(lua.runCode(args.getFirst(), args.subList(1, args.size())));
        return args.size();
    }

    /* End startup and use the default status when the script ran to completion. */
    private void finishScript(boolean exited)
    {
        if (exited)
            exitRequested = true;
        else
            requestExit();
    }

    /* Supply editor dependencies to scripted commands without starting the display. */
    private void prepareScripting()
    {
        try
        {
            Injector.bindInstance(GlobalSettings.class, loadSettings());
            Injector.bindImplementation(WordProcessor.class, WordProcessorImpl.class);
        }
        catch (IOException e)
        {
            throw new IllegalArgumentException(e.getMessage(), e);
        }
    }

    /* Convert and exit during argument processing, before initialising the display. */
    private int doConvert(ImmutableList<String> args)
    {
        requireArguments(args, 2, "--convert must have two arguments");
        try
        {
            CommandLineConversion.convert(args.get(0), args.get(1), loadSettings());
        }
        catch (IOException e)
        {
            throw new IllegalArgumentException(e.getMessage(), e);
        }
        requestExit();
        return args.size();
    }

    /* Configuration overrides affect later help as well as eventual startup. */
    private int doConfig(ImmutableList<String> args)
    {
        requireArguments(args, 1, "--config must have an argument");
        configFile = args.get(0);
        return 1;
    }

    /* Allow one startup document request, whether explicit or from the recents list. */
    private void checkStartupFile()
    {
        if (startupFilename != null || openRecent)
            throw new IllegalArgumentException("you may only specify one filename");
    }

    private int doFilename(ImmutableList<String> args)
    {
        checkStartupFile();
        startupFilename = Path
                .of(args.getFirst())
                .toAbsolutePath()
                .toString();
        return 1;
    }

    private int doRecent(ImmutableList<String> args)
    {
        checkStartupFile();
        openRecent = true;
        return 0;
    }

    /* Defer the override until screen initialisation has selected its default. */
    private int do8Bit(ImmutableList<String> args)
    {
        noUnicode = true;
        return 0;
    }

    /* The display backend handles this option itself, as in Lua. */
    private int doNothing(ImmutableList<String> args)
    {
        return 0;
    }

    /* Report the same missing-argument diagnostics as the Lua callbacks. */
    private void requireArguments(ImmutableList<String> args, int count, String message)
    {
        if (args.size() < count)
            throw new IllegalArgumentException(message);
    }

    /* Register all Lua command-line options and aliases before processing the input. */
    void parseArguments(ImmutableList<String> args)
    {
        ArgumentParser
                .builder()
                .onOption("h", this::doHelp)
                .onOption("help", this::doHelp)
                .onOption("lua", this::doLua)
                .onOption("exec", this::doExec)
                .onOption("c", this::doConvert)
                .onOption("convert", this::doConvert)
                .onOption("config", this::doConfig)
                .onOption("8", this::do8Bit)
                .onOption("no-unicode", this::do8Bit)
                .onOption("r", this::doRecent)
                .onOption("recent", this::doRecent)
                .onOption("no-ncurses-colour", this::doNothing)
                .onFilenames(this::doFilename)
                .onUnknownOption(option -> {
                    throw new IllegalArgumentException(
                            "unrecognised option '" + option + "' --- try --help for help");
                })
                .parse(args);
    }

    public void run(String[] args) throws IOException
    {
        /* Command-line exits and errors must complete before initialising the display. */
        try
        {
            parseArguments(ImmutableList.copyOf(args));
        }
        catch (IllegalArgumentException e)
        {
            err.println("wordgrinder: " + e.getMessage());
            system.exit(1);
            return;
        }
        if (exitRequested)
            return;

        /* Load the saved preferences before constructing the editor. */
        GlobalSettings settings;
        try
        {
            settings = loadSettings();
        }
        catch (IOException | IllegalArgumentException e)
        {
            err.println("wordgrinder: " + e.getMessage());
            system.exit(1);
            return;
        }
        Injector.bindInstance(GlobalSettings.class, settings);

        /* Resolve --recent only after loading the saved preferences. */
        String filename = openRecent ? settings.recents
                .stream()
                .filter(path -> path != null && !path.isEmpty())
                .findFirst()
                .orElse(null) : startupFilename;

        /* Run the word processor with the display active. */
        try
        {
            screen.screenInit(args);
            if (noUnicode)
                screen.setUnicode(false);
            screen.initScreen();
            try
            {
                Injector.bindImplementation(WordProcessor.class, WordProcessorImpl.class);
                Injector
                        .create(WordProcessor.class)
                        .run(filename, !openRecent);
            }
            finally
            {
                screen.deinitScreen();
            }
        }
        catch (Exception e)
        {
            e.printStackTrace();
            system.exit(1);
        }
    }

    /* Both interactive startup and headless conversion use the saved preferences. */
    private GlobalSettings loadSettings() throws IOException
    {
        String configDirectory = system.getConfigDirectory();
        if (configFile != null)
        {
            try
            {
                return GlobalSettings.loadGlobalSettings(configDirectory, Path.of(configFile));
            }
            catch (IOException | IllegalArgumentException e)
            {
                throw new IOException("Could not load settings from '" + configFile + "': " + e.getMessage(), e);
            }
        }

        try
        {
            return GlobalSettings.loadGlobalSettings(configDirectory);
        }
        catch (IOException | IllegalArgumentException e)
        {
            err.println("wordgrinder: Could not load settings: " + e.getMessage());
            return new GlobalSettings();
        }
    }

}
