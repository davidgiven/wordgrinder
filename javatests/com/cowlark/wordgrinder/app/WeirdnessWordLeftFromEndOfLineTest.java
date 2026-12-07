package com.cowlark.wordgrinder.app;

import com.cowlark.wordgrinder.app.NavigationActions.GotoEndOfLineAction;
import com.cowlark.wordgrinder.app.NavigationActions.GotoPreviousWordAction;
import com.cowlark.wordgrinder.app.TypingActions.InsertStringIntoParagraphAction;
import com.cowlark.wordgrinder.document.Document;
import com.cowlark.wordgrinder.document.Position;
import com.cowlark.wordgrinder.ui.Action;
import com.cowlark.wordgrinder.ui.FailedActionException;
import org.junit.Test;

import static org.assertj.core.api.Assertions.assertThat;

public class WeirdnessWordLeftFromEndOfLineTest extends WordProcessorTestSupport
{
    /* Moves to the last word start. */
    @Test
    public void movesToTheLastWordStart() throws FailedActionException
    {
        Fixture fixture = new Fixture();
        Document document = fixture.processor.getCurrentDocument();

        document.wrap(80);
        Action
                .of(InsertStringIntoParagraphAction.class)
                .execute("foo bar baz");
        assertThat(document.paragraphs).hasSize(1);
        Action
                .of(GotoEndOfLineAction.class)
                .execute();
        Action
                .of(GotoPreviousWordAction.class)
                .execute();
        assertThat(new Position(document.cursorParagraph, document.cursorWord, document.cursorOffset))
                .isEqualTo(new Position(0, 2, 0));
    }
}
