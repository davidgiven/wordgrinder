package com.cowlark.wordgrinder.app;

import com.cowlark.wordgrinder.app.ApplicationActions.SetMarkAction;
import com.cowlark.wordgrinder.app.NavigationActions.GotoBeginningOfWordAction;
import com.cowlark.wordgrinder.app.NavigationActions.GotoEndOfWordAction;
import com.cowlark.wordgrinder.app.NavigationActions.GotoPreviousWordAction;
import com.cowlark.wordgrinder.app.TypingActions.DeleteAction;
import com.cowlark.wordgrinder.app.TypingActions.InsertStringIntoParagraphAction;
import com.cowlark.wordgrinder.document.Document;
import com.cowlark.wordgrinder.ui.Action;
import com.cowlark.wordgrinder.ui.FailedActionException;
import org.junit.Test;

import static org.assertj.core.api.Assertions.assertThat;

public class WeirdnessReplacingWordsTest extends WordProcessorTestSupport
{
    /* Leaves an empty word when deleting its contents. */
    @Test
    public void leavesAnEmptyWordWhenDeletingItsContents() throws FailedActionException
    {
        Fixture fixture = new Fixture();
        Document document = fixture.processor.getCurrentDocument();

        Action
                .of(InsertStringIntoParagraphAction.class)
                .execute("foo bar baz");
        Action
                .of(GotoPreviousWordAction.class)
                .execute();
        Action
                .of(GotoPreviousWordAction.class)
                .execute();
        Action
                .of(GotoBeginningOfWordAction.class)
                .execute();
        Action
                .of(SetMarkAction.class)
                .execute();
        Action
                .of(GotoEndOfWordAction.class)
                .execute();
        Action
                .of(DeleteAction.class)
                .execute();
        assertThat(document.getParagraphs()
                .getFirst()
                .getWords()).containsExactly("foo", "", "baz");
    }
}
