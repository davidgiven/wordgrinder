package com.cowlark.wordgrinder.app;

import com.cowlark.wordgrinder.app.NavigationActions.GotoPreviousWordAction;
import com.cowlark.wordgrinder.app.TypingActions.InsertStringIntoParagraphAction;
import com.cowlark.wordgrinder.document.Document;
import com.cowlark.wordgrinder.document.Position;
import com.cowlark.wordgrinder.ui.Action;
import com.cowlark.wordgrinder.ui.FailedActionException;
import org.junit.Test;

import static org.assertj.core.api.Assertions.assertThat;

public class WeirdnessWordLeftOnFirstWordInDocTest extends WordProcessorTestSupport
{
    /* Moves to the first word start. */
    @Test
    public void movesToTheFirstWordStart() throws FailedActionException
    {
        Fixture fixture = new Fixture();
        Document document = fixture.processor.getCurrentDocument();

        document.wrap(80);
        Action
                .of(InsertStringIntoParagraphAction.class)
                .execute("foobarbaz");
        assertThat(document.paragraphs).hasSize(1);
        Action
                .of(GotoPreviousWordAction.class)
                .execute();
        assertThat(new Position(document.cursorParagraph, document.cursorWord, document.cursorOffset))
                .isEqualTo(new Position(0, 0, 0));
    }
}
