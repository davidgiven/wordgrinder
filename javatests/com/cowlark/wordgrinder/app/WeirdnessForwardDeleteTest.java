package com.cowlark.wordgrinder.app;

import com.cowlark.wordgrinder.app.NavigationActions.GotoBeginningOfParagraphAction;
import com.cowlark.wordgrinder.app.TypingActions.DeleteNextCharAction;
import com.cowlark.wordgrinder.app.TypingActions.InsertStringIntoParagraphAction;
import com.cowlark.wordgrinder.document.Document;
import com.cowlark.wordgrinder.document.Position;
import com.cowlark.wordgrinder.ui.Action;
import com.cowlark.wordgrinder.ui.FailedActionException;
import org.junit.Test;

import static org.assertj.core.api.Assertions.assertThat;

public class WeirdnessForwardDeleteTest extends WordProcessorTestSupport
{
    /* Deletes across the leading word boundary. */
    @Test
    public void deletesAcrossTheLeadingWordBoundary() throws FailedActionException
    {
        Fixture fixture = new Fixture();
        Document document = fixture.processor.getCurrentDocument();

        Action
                .of(InsertStringIntoParagraphAction.class)
                .execute("abcd");
        Action
                .of(GotoBeginningOfParagraphAction.class)
                .execute();
        Action
                .of(InsertStringIntoParagraphAction.class)
                .execute(" ");
        Action
                .of(DeleteNextCharAction.class)
                .execute();
        assertThat(document.paragraphs
                .get(0)
                .style()).isEqualTo("P");
        assertThat(document.paragraphs
                .getFirst()
                .words()).containsExactly("bcd");
        assertThat(new Position(document.cursorParagraph, document.cursorWord, document.cursorOffset))
                .isEqualTo(new Position(0, 0, 0));
    }
}
