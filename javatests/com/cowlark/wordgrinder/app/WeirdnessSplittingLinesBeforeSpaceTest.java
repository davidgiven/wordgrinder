package com.cowlark.wordgrinder.app;

import com.cowlark.wordgrinder.app.NavigationActions.GotoNextCharWAction;
import com.cowlark.wordgrinder.app.NavigationActions.GotoPreviousCharWAction;
import com.cowlark.wordgrinder.app.TypingActions.DeletePreviousCharAction;
import com.cowlark.wordgrinder.app.TypingActions.InsertStringIntoParagraphAction;
import com.cowlark.wordgrinder.app.TypingActions.SplitCurrentParagraphAction;
import com.cowlark.wordgrinder.app.TypingActions.SplitCurrentWordAction;
import com.cowlark.wordgrinder.document.Document;
import com.cowlark.wordgrinder.document.Position;
import com.cowlark.wordgrinder.ui.Action;
import com.cowlark.wordgrinder.ui.FailedActionException;
import org.junit.Test;

import static org.assertj.core.api.Assertions.assertThat;

public class WeirdnessSplittingLinesBeforeSpaceTest extends WordProcessorTestSupport
{
    /* Removes the space before text in the new paragraph. */
    @Test
    public void removesTheSpaceBeforeTextInTheNewParagraph() throws FailedActionException
    {
        Fixture fixture = new Fixture();
        Document document = fixture.processor.getCurrentDocument();

        Action
                .of(InsertStringIntoParagraphAction.class)
                .execute("foo");
        Action
                .of(SplitCurrentWordAction.class)
                .execute();
        Action
                .of(InsertStringIntoParagraphAction.class)
                .execute("bar");
        Action
                .of(GotoPreviousCharWAction.class)
                .execute();
        Action
                .of(GotoPreviousCharWAction.class)
                .execute();
        Action
                .of(GotoPreviousCharWAction.class)
                .execute();
        Action
                .of(GotoPreviousCharWAction.class)
                .execute();
        Action
                .of(SplitCurrentParagraphAction.class)
                .execute();
        Action
                .of(GotoNextCharWAction.class)
                .execute();
        Action
                .of(DeletePreviousCharAction.class)
                .execute();
        assertThat(document.paragraphs
                .getFirst()
                .words()).containsExactly("foo");
        assertThat(document.paragraphs
                .get(1)
                .words()).containsExactly("bar");
        assertThat(new Position(document.cursorParagraph, document.cursorWord, document.cursorOffset))
                .isEqualTo(new Position(1, 0, 0));
    }
}
