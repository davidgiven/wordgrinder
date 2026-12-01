package com.cowlark.wordgrinder.app;

import static org.assertj.core.api.Assertions.assertThat;

import com.cowlark.wordgrinder.app.autosave.AutosaveDocumentSetSettings;
import com.cowlark.wordgrinder.app.scrapbook.ScrapbookDocumentSetSettings;
import com.cowlark.wordgrinder.app.smartquotes.SmartQuotesDocumentSetSettings;
import com.cowlark.wordgrinder.app.spillchocker.SpillchockerDocumentSetSettings;
import com.cowlark.wordgrinder.app.statusbar_pagecount.StatusbarPageCountDocumentSetSettings;
import com.cowlark.wordgrinder.document.GlobalSettings;
import com.cowlark.wordgrinder.fileio.Dumpable;
import com.cowlark.wordgrinder.fileio.Dumper;
import com.cowlark.wordgrinder.fileio.Undumper;
import org.junit.Test;
import java.io.BufferedReader;
import java.io.PrintWriter;
import java.io.StringReader;
import java.io.StringWriter;
import java.util.List;

/**
 * Checks compatibility with the saved Lua addon structures.
 */
public final class SettingsTest
{
    /* Read headerless Lua metadata through the production reader. */
    private static void read(Object target, String text) throws Exception
    {
        new Undumper().undump(target, new BufferedReader(new StringReader(text)));
    }

    /* Write headerless metadata through the production writer. */
    private static String dump(Object target)
    {
        StringWriter output = new StringWriter();
        new Dumper().dump(target, new PrintWriter(output));
        return output.toString();
    }

    /* Global fields retain their Lua names, including the indexed recents list. */
    @Test
    public void globalSettingsReadLuaPathsAndRoundTrip() throws Exception
    {
        GlobalSettings settings = new GlobalSettings();
        read(
                settings,
                ".debug.memory: true\n.directories.templates: \"/templates\"\n" +
                        ".gui.font_size: 24\n.lookandfeel.palette: \"Dark\"\n" +
                        ".recents.1: \"first.wg\"\n.recents.2: \"second.wg\"\n" +
                        ".systemdictionary.filename: \"/dictionary\"\n.future.option: true\n");

        /* Check the values were assigned to typed fields rather than unknown metadata. */
        assertThat(settings.debug.memory).isTrue();
        assertThat(settings.directories.templates).isEqualTo("/templates");
        assertThat(settings.gui.font_size).isEqualTo(24);
        assertThat(settings.lookandfeel.palette).isEqualTo("Dark");
        assertThat(settings.recents).containsExactly("first.wg", "second.wg");
        assertThat(settings.systemdictionary.filename).isEqualTo("/dictionary");
        assertThat(settings.remaining).hasSize(1);

        /* Repeated loading preserves both typed fields and unknown metadata. */
        GlobalSettings restored = new GlobalSettings();
        read(restored, dump(settings));
        assertThat(dump(restored)).isEqualTo(dump(settings));
    }

    /* Each document addon uses its original key, even when its filename differs. */
    @Test
    public void documentSettingsReadLuaPathsAndRetainDefaults() throws Exception
    {
        Addons settings = new Addons();
        read(
                settings,
                ".autosave.enabled: true\n.autosave.period: 2\n" +
                        ".autosave.lastsaved: 1700000000\n.scrapbook.document: \"Clippings\"\n" +
                        ".smartquotes.doublequotes: true\n.spellchecker.enabled: true\n" +
                        ".pagecount.wordsperpage: 300\n");

        /* Missing properties retain the addon registration defaults. */
        assertThat(settings.autosave.enabled).isTrue();
        assertThat(settings.autosave.period).isEqualTo(2);
        assertThat(settings.autosave.lastsaved).isEqualTo(Long.valueOf(1700000000L));
        assertThat(settings.autosave.pattern).isEqualTo("%F.autosave.%T.wg");
        assertThat(settings.scrapbook.document).isEqualTo("Clippings");
        assertThat(settings.scrapbook.timestamp).isTrue();
        assertThat(settings.smartquotes.doublequotes).isTrue();
        assertThat(settings.smartquotes.leftdouble).isEqualTo("“");
        assertThat(settings.spellchecker.enabled).isTrue();
        assertThat(settings.spellchecker.usesystemdictionary).isTrue();
        assertThat(settings.pagecount.wordsperpage).isEqualTo(300);

        /* Serialisation preserves every defined document setting. */
        Addons restored = new Addons();
        read(restored, dump(settings));
        assertThat(dump(restored)).isEqualTo(dump(settings));
    }

    /* Model only the document addon container needed to check saved field paths. */
    public static class Addons
    {
        @Dumpable
        public AutosaveDocumentSetSettings autosave = new AutosaveDocumentSetSettings();
        @Dumpable
        public ScrapbookDocumentSetSettings scrapbook =
                new ScrapbookDocumentSetSettings();
        @Dumpable
        public SmartQuotesDocumentSetSettings smartquotes =
                new SmartQuotesDocumentSetSettings();
        @Dumpable
        public SpillchockerDocumentSetSettings spellchecker =
                new SpillchockerDocumentSetSettings();
        @Dumpable
        public StatusbarPageCountDocumentSetSettings pagecount =
                new StatusbarPageCountDocumentSetSettings();
    }
}
