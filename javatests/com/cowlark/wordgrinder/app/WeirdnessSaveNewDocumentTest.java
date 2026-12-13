package com.cowlark.wordgrinder.app;

import com.cowlark.wordgrinder.app.DocumentSetActions.AddBlankDocumentAction;
import com.cowlark.wordgrinder.app.DocumentSetActions.ChangeDocumentAction;
import com.cowlark.wordgrinder.app.FileActions.LoadDocumentSetAction;
import com.cowlark.wordgrinder.app.FileActions.SaveCurrentDocumentAsAction;
import com.cowlark.wordgrinder.app.TypingActions.InsertStringIntoParagraphAction;
import com.cowlark.wordgrinder.document.Paragraph;
import com.cowlark.wordgrinder.ui.Action;
import org.junit.Test;

import static org.assertj.core.api.Assertions.assertThat;

public class WeirdnessSaveNewDocumentTest extends WordProcessorTestSupport
{
    /* Round trips both documents and their paragraphs. */
    @Test
    public void roundTripsBothDocumentsAndTheirParagraphs() throws Exception
    {
        Fixture fixture = new Fixture();
        Action
                .of(InsertStringIntoParagraphAction.class)
                .execute("fnord");
        Action
                .of(AddBlankDocumentAction.class)
                .execute("other");
        Action
                .of(InsertStringIntoParagraphAction.class)
                .execute("blarg");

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

        Action
                .of(ChangeDocumentAction.class)
                .execute("main");
        Paragraph main = fixture.processor.getCurrentDocument().getParagraphs().getFirst();
        assertThat(main.getWords()).containsExactly("fnord");
        assertThat(main.getStyle()).isEqualTo("P");

        Action
                .of(ChangeDocumentAction.class)
                .execute("other");
        Paragraph other = fixture.processor.getCurrentDocument().getParagraphs().getFirst();
        assertThat(other.getWords()).containsExactly("blarg");
        assertThat(other.getStyle()).isEqualTo("P");
    }
}
