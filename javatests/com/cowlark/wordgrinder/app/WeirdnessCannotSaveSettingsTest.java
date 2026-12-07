package com.cowlark.wordgrinder.app;

import com.cowlark.wordgrinder.document.GlobalSettings;
import org.junit.Test;
import java.nio.file.Path;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

public class WeirdnessCannotSaveSettingsTest extends WordProcessorTestSupport
{
    /* Saves and reloads global settings. */
    @Test
    public void savesAndReloadsGlobalSettings() throws Exception
    {
        Path directory = files
                .getRoot()
                .toPath();
        Path filename = directory.resolve("testfile");
        GlobalSettings settings = GlobalSettings.loadGlobalSettings(directory.toString(), filename);
        settings.lookandfeel.maxwidth = 81;
        settings.lookandfeel.denseparagraphs = true;
        settings.gui.font_regular = "one";
        settings.remaining = Map.of(".custom.array.1", "1", ".custom.array.2", "2",
                ".custom.array.3", "3", ".custom.array.foo", "\"bar\"");
        settings.saveGlobalSettings(directory.toString());

        GlobalSettings restored = GlobalSettings.loadGlobalSettings(directory.toString(), filename);
        assertThat(restored.lookandfeel.maxwidth).isEqualTo(81);
        assertThat(restored.lookandfeel.denseparagraphs).isTrue();
        assertThat(restored.gui.font_regular).isEqualTo("one");
        assertThat(restored.remaining).isEqualTo(settings.remaining);
    }
}
