package com.cowlark.wordgrinder.app;

import com.cowlark.wordgrinder.BuildInfo;
import com.cowlark.wordgrinder.app.FileActions.LoadDocumentSetAction;
import com.cowlark.wordgrinder.app.FileActions.SaveCurrentDocumentAsAction;
import com.cowlark.wordgrinder.document.DocumentSet;
import com.cowlark.wordgrinder.fileio.DocumentSetLoader;
import com.cowlark.wordgrinder.ui.Action;
import org.junit.Test;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;

import static org.assertj.core.api.Assertions.assertThat;

public class WeirdnessUpgrade06WithClipboardTest extends WordProcessorTestSupport
{
    /* Upgrades and saves a set with a legacy clipboard. */
    @Test
    public void upgradesAndSavesASetWithALegacyClipboard() throws Exception
    {
        Fixture fixture = new Fixture();
        Path source = files
                .newFile("old.wg")
                .toPath();
        try (InputStream input = getClass().getResourceAsStream("/0.6-with-clipboard.wg"))
        {
            assertThat(input).isNotNull();
            Files.copy(input, source, StandardCopyOption.REPLACE_EXISTING);
        }
        fixture.keys(" ");
        Action
                .of(LoadDocumentSetAction.class)
                .execute(source.toString());

        String filename = files
                .getRoot()
                .toPath()
                .resolve("upgraded.wg")
                .toString();
        Action
                .of(SaveCurrentDocumentAsAction.class)
                .execute(filename);
        DocumentSet upgraded = DocumentSetLoader.load(filename);

        assertThat(upgraded.getFileFormat()).isEqualTo(BuildInfo.FILE_FORMAT);
        assertThat(upgraded.getCurrentDocument().getParagraphs()).isNotEmpty();
    }
}
