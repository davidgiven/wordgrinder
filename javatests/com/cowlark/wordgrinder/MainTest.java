package com.cowlark.wordgrinder;

import com.cowlark.wordgrinder.app.ClipboardActions.CopyAction;
import com.cowlark.wordgrinder.app.WordProcessor;
import com.cowlark.wordgrinder.document.Document;
import com.cowlark.wordgrinder.document.DocumentSet;
import com.cowlark.wordgrinder.document.Paragraph;
import com.cowlark.wordgrinder.fileio.DocumentSetLoader;
import com.cowlark.wordgrinder.fileio.DocumentSetSaver;
import com.cowlark.wordgrinder.nativeinterface.Display;
import com.cowlark.wordgrinder.nativeinterface.Screen;
import com.cowlark.wordgrinder.nativeinterface.System;
import com.cowlark.wordgrinder.settings.GlobalSettings;
import com.cowlark.wordgrinder.utils.Injector;
import com.google.common.collect.ImmutableList;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import org.mockito.InOrder;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.zip.ZipFile;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

public class MainTest
{
    @Rule public final TemporaryFolder files = new TemporaryFolder();

    /* Any screen or display call means command-line processing failed to stop startup. */
    private static <T> T unusedBackend(Class<T> type)
    {
        return mock(type, invocation -> {
            throw new AssertionError("Unexpected backend call: " + invocation
                    .getMethod()
                    .getName());
        });
    }

    /* Help shows the default settings path and exits before using the display. */
    @Test
    public void helpShowsDefaultSettingsPath() throws Exception
    {
        String expected = "WordGrinder version " + BuildInfo.VERSION + " © 2007-2020 David Given\n" + """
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
                
                    /config/settings.dat
                
                """;
        for (String option : List.of("-h", "--help"))
        {
            Result result = run(option, "--unknown");
            assertThat(result.output()).isEqualTo(expected);
            assertThat(result.exits()).containsExactly(0);
        }
    }

    /* Configuration changes are visible to subsequent help output. */
    @Test
    public void configOverridesDefaultHelpPath() throws Exception
    {
        Result result = run("--config", "custom.dat", "--help");
        assertThat(result.output()).endsWith("    custom.dat\n\n");
        assertThat(result.exits()).containsExactly(0);
    }

    /* Load recents from the selected file and route subsequent saves to it. */
    @Test
    public void loadsAndSavesAlternateSettingsFile() throws Exception
    {
        Fixture fixture = new Fixture();
        Screen screen = mock(Screen.class);
        WordProcessor processor = mock(WordProcessor.class);
        Injector.bindInstance(Screen.class, screen);
        Injector.bindInstance(WordProcessor.class, processor);
        String config = files
                .newFolder("default")
                .toString();
        Path alternate = files
                .getRoot()
                .toPath()
                .resolve("alternate.dat");
        when(fixture.system.getConfigDirectory()).thenReturn(config);

        /* Give each file a distinct first entry, then open the alternate recent. */
        GlobalSettings defaults = new GlobalSettings();
        defaults.recents.add("default.wg");
        defaults.saveGlobalSettings(config);
        GlobalSettings selected = GlobalSettings.loadGlobalSettings(config, alternate);
        selected.recents.add("alternate.wg");
        selected.saveGlobalSettings(config);
        Injector
                .createFresh(Main.class)
                .run(new String[]{"--config", alternate.toString(), "--recent"});
        verify(processor).run("alternate.wg", false);

        /* Persist a session edit and verify the selected file received it. */
        GlobalSettings active = Injector.create(GlobalSettings.class);
        active.recents.add("saved.wg");
        active.saveGlobalSettings(config);
        assertThat(GlobalSettings.loadGlobalSettings(config, alternate).recents)
                .containsExactly("alternate.wg", "saved.wg");
        assertThat(GlobalSettings.loadGlobalSettings(config).recents).containsExactly("default.wg");
    }

    /* Validate required arguments before running command-line actions. */
    @Test
    public void reportsMissingArguments() throws Exception
    {
        for (String option : List.of("lua", "exec", "config"))
            assertError("--" + option + " must have an argument", "--" + option);
        for (String option : List.of("-c", "--convert"))
        {
            assertError("--convert must have two arguments", option);
            assertError("--convert must have two arguments", option, "source.wg");
        }
    }

    /* Both Lua entry points pass the remaining arguments through and exit headlessly. */
    @Test
    public void runsLuaCodeAndFiles() throws Exception
    {
        String code = """
                local first, second = ...
                assert(first == 'one' and second == '--two')
                Cmd.InsertStringIntoWord(first)
                Cmd.GotoBeginningOfDocument()
                """;
        Path script = files.newFile("script.lua").toPath();
        Files.writeString(script, code);
        for (Result result : List.of(
                run("--lua", script.toString(), "one", "--two"),
                run("--exec", code, "one", "--two")))
        {
            assertThat(result.output()).isEmpty();
            assertThat(result.exits()).containsExactly(0);
        }
    }

    /* Report Lua failures through the existing command-line error path. */
    @Test
    public void reportsLuaErrors() throws Exception
    {
        Result result = run("--exec", "error('script failed')");
        assertThat(result.output()).startsWith("wordgrinder: ").contains("script failed");
        assertThat(result.exits()).containsExactly(1);
    }

    /* Dispatch both command overloads and report a call with the wrong arity as a Lua error. */
    @Test
    public void dispatchesLuaCommandOverloads() throws Exception
    {
        Fixture fixture = new Fixture();
        CopyAction copy = mock(CopyAction.class);
        Injector.bindInstance(CopyAction.class, copy);

        /* Call each overload through Lua before checking that extra arguments are rejected. */
        fixture.main.run(new String[]{"--exec", """
                Cmd.Copy()
                Cmd.Copy(true)
                local ok, message = pcall(Cmd.Copy, true, false)
                assert(not ok and message:find('unexpected number of arguments', 1, true))
                """});
        verify(copy).execute();
        verify(copy).execute(true);
        assertThat(fixture.exits).containsExactly(0);
    }

    /* Override the backend default after screenInit and before the editor starts. */
    @Test
    public void disablesUnicodeForBothAliases() throws Exception
    {
        for (String option : List.of("-8", "--no-unicode"))
        {
            Fixture fixture = new Fixture();
            Screen screen = mock(Screen.class);
            String[] args = {option};
            Injector.bindInstance(Screen.class, screen);
            Injector.bindInstance(WordProcessor.class, mock(WordProcessor.class));
            Injector
                    .createFresh(Main.class)
                    .run(args);

            InOrder startup = inOrder(screen);
            startup
                    .verify(screen)
                    .screenInit(args);
            startup
                    .verify(screen)
                    .setUnicode(false);
            startup
                    .verify(screen)
                    .initScreen();
            assertThat(fixture.exits).isEmpty();
        }
    }

    /* Resolve positional and recent paths before handing startup to the editor. */
    @Test
    public void selectsStartupDocument() throws Exception
    {
        Fixture fixture = new Fixture();
        WordProcessor processor = mock(WordProcessor.class);
        Injector.bindInstance(WordProcessor.class, processor);
        Injector.bindInstance(Screen.class, mock(Screen.class));
        String config = files
                .newFolder()
                .toString();
        when(fixture.system.getConfigDirectory()).thenReturn(config);
        Injector
                .createFresh(Main.class)
                .run(new String[]{"relative.wg"});
        verify(processor).run(Path
                .of("relative.wg")
                .toAbsolutePath()
                .toString(), true);

        /* Both aliases select the first persisted recent path. */
        GlobalSettings settings = new GlobalSettings();
        settings.recents.addAll(List.of("latest.wg", "older.wg"));
        settings.saveGlobalSettings(config);
        for (String option : List.of("-r", "--recent"))
            Injector
                    .createFresh(Main.class)
                    .run(new String[]{option});
        verify(processor, org.mockito.Mockito.times(2)).run("latest.wg", false);
    }

    /* A second startup request is a command-line error. */
    @Test
    public void rejectsMultipleStartupRequests() throws Exception
    {
        for (String[] args : List.of(new String[]{"a.wg", "b.wg"}, new String[]{"-r", "a.wg"},
                new String[]{"a.wg", "--recent"}, new String[]{"-r", "--recent"}))
            assertError("you may only specify one filename", args);
    }

    /* Convert files headlessly and keep a document suffix with spaces and dots intact. */
    @Test
    public void convertsFilesWithoutStartingTheDisplay() throws Exception
    {
        Path text = files
                .newFile("source.txt")
                .toPath();
        Files.writeString(text, "Selected conversion text.");
        Path named = files
                .getRoot()
                .toPath()
                .resolve("named.wg");
        Result imported = run("-c" + text + ":Chapter 1.2", named.toString(), "--unknown");
        assertThat(imported.exits()).containsExactly(0);
        DocumentSet ds = DocumentSetLoader.load(named.toString());
        assertThat(ds.current.name).isEqualTo("Chapter 1.2");

        /* Select the named document even when the file's current document is different. */
        Document other = new Document();
        other.name = "Other";
        other.paragraphs.set(0,
                Paragraph
                        .builder()
                        .setDocumentStyle("P")
                        .setWords("Other", "content.")
                        .build());
        ds.documents.add(other);
        ds.current = other;
        DocumentSetSaver.save(named.toString(), ds);

        Path odt = files
                .getRoot()
                .toPath()
                .resolve("out.odt");
        Result exported = run("--convert", named + ":Chapter 1.2", odt.toString());
        assertThat(exported.exits()).containsExactly(0);
        try (ZipFile zip = new ZipFile(odt.toFile());
                InputStream content = zip.getInputStream(zip.getEntry("content.xml")))
        {
            assertThat(new String(content.readAllBytes(), StandardCharsets.UTF_8))
                    .contains("Selected<text:s/>conversion<text:s/>text.")
                    .doesNotContain("Other<text:s/>content.");
        }
    }

    /* The output file never accepts a document suffix. */
    @Test
    public void rejectsOutputDocumentSelection() throws Exception
    {
        assertError("you cannot specify a document name for the output file",
                "--convert", "source.wg", "destination.odt:Chapter");
    }

    /* The backend colour option remains an intentional no-op. */
    @Test
    public void acceptsBackendColourOption()
    {
        new Fixture().main.parseArguments(ImmutableList.of("--no-ncurses-colour"));
    }

    /* CLI errors have the Lua prefix, no stack trace, and exit status one. */
    @Test
    public void reportsUnknownOptions() throws Exception
    {
        assertError("unrecognised option 'unknown' --- try --help for help", "--unknown");
    }

    private void assertError(String message, String... args) throws Exception
    {
        Result result = run(args);
        assertThat(result.output()).isEqualTo("wordgrinder: " + message + "\n");
        assertThat(result.exits()).containsExactly(1);
    }

    /* Capture stderr while allowing injected exit() to return, checking startup still stops. */
    private Result run(String... args) throws Exception
    {
        Fixture fixture = new Fixture();
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        PrintStream previous = java.lang.System.err;
        try (PrintStream err = new PrintStream(output, true, StandardCharsets.UTF_8))
        {
            java.lang.System.setErr(err);
            fixture.main.run(args);
        }
        finally
        {
            java.lang.System.setErr(previous);
        }
        return new Result(output.toString(StandardCharsets.UTF_8), fixture.exits);
    }

    private static class Fixture
    {
        final List<Integer> exits = new ArrayList<>();
        final System system = mock(System.class);
        final Main main = createMain();

        /* Resolve the entry point with a backend that rejects display initialisation. */
        private Main createMain()
        {
            Injector.resetForTesting();
            Injector.bindInstance(Screen.class, unusedBackend(Screen.class));
            Injector.bindInstance(Display.class, unusedBackend(Display.class));
            when(system.getConfigDirectory()).thenReturn("/config");
            doAnswer(invocation -> {
                exits.add(invocation.getArgument(0));
                return null;
            })
                    .when(system)
                    .exit(anyInt());
            Injector.bindInstance(System.class, system);
            return Injector.create(Main.class);
        }
    }

    private record Result(String output, List<Integer> exits) {}
}
