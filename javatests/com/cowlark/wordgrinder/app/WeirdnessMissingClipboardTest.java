package com.cowlark.wordgrinder.app;

import com.cowlark.wordgrinder.app.ClipboardActions.CopyAction;
import com.cowlark.wordgrinder.app.FileActions.LoadDocumentSetAction;
import com.cowlark.wordgrinder.app.FileActions.SaveCurrentDocumentAsAction;
import com.cowlark.wordgrinder.document.Document;
import com.cowlark.wordgrinder.document.Paragraph;
import com.cowlark.wordgrinder.document.Position;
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
        document.setParagraph(0, fixture.paragraph("The", "quick", "brown", "fox", "jumps"));
        document.addParagraph(fixture
                .paragraph("over", "the", "lazy")
                .withStyle("RAW"));
        document.addParagraph(fixture.paragraph("dog."));
        document.setMark(new Position(0, 0, 1));
        document.setCursor(new Position(2, document.getCursor().word(), 3));
        Action
                .of(CopyAction.class)
                .execute();

        DocumentClipboard clipboard = Injector.create(DocumentClipboard.class);
        assertThat(clipboard.read().getParagraphs()).hasSize(3);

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

        assertThat(clipboard.read().getParagraphs())
                .extracting(Paragraph::getStyle)
                .containsExactly("P", "RAW", "P");
    }
}
