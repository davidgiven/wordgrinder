package com.cowlark.wordgrinder.app;

import com.cowlark.wordgrinder.app.ClipboardActions.CopyAction;
import com.cowlark.wordgrinder.app.FileActions.LoadDocumentSetAction;
import com.cowlark.wordgrinder.app.FileActions.SaveCurrentDocumentAsAction;
import com.cowlark.wordgrinder.document.Document;
import com.cowlark.wordgrinder.document.Paragraph;
import com.cowlark.wordgrinder.fileio.DocumentClipboard;
import com.cowlark.wordgrinder.ui.Action;
import com.cowlark.wordgrinder.utils.Injector;
import org.junit.Test;

import static org.assertj.core.api.Assertions.assertThat;

public class WeirdnessMissingClipboardTest extends WordProcessorTestSupport
{
    /* Retains the system clipboard across save and load. */
    @Test
    public void retainsTheSystemClipboardAcrossSaveAndLoad() throws Exception
    {
        Fixture fixture = new Fixture();
        Document document = fixture.processor.getCurrentDocument();
        document.paragraphs.set(0, fixture.paragraph("The", "quick", "brown", "fox", "jumps"));
        document.paragraphs.add(fixture
                .paragraph("over", "the", "lazy")
                .withStyle("RAW"));
        document.paragraphs.add(fixture.paragraph("dog."));
        document.markParagraph = 0;
        document.markWord = 0;
        document.markOffset = 1;
        document.cursorParagraph = 2;
        document.cursorOffset = 3;
        Action
                .of(CopyAction.class)
                .execute();

        DocumentClipboard clipboard = Injector.create(DocumentClipboard.class);
        assertThat(clipboard.read().paragraphs).hasSize(3);

        String filename = files
                .getRoot()
                .toPath()
                .resolve("test.wg")
                .toString();
        Action
                .of(SaveCurrentDocumentAsAction.class)
                .execute(filename);
        Action
                .of(LoadDocumentSetAction.class)
                .execute(filename);

        assertThat(clipboard.read().paragraphs)
                .extracting(Paragraph::style)
                .containsExactly("P", "RAW", "P");
    }
}
