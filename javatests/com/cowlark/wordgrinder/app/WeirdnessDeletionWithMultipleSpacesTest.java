package com.cowlark.wordgrinder.app;

import com.cowlark.wordgrinder.app.NavigationActions.GotoPreviousCharAction;
import com.cowlark.wordgrinder.app.TypingActions.DeletePreviousCharAction;
import com.cowlark.wordgrinder.app.TypingActions.InsertStringIntoParagraphAction;
import com.cowlark.wordgrinder.app.TypingActions.SplitCurrentWordAction;
import com.cowlark.wordgrinder.document.Document;
import com.cowlark.wordgrinder.ui.Action;
import com.cowlark.wordgrinder.ui.FailedActionException;
import org.junit.Test;

import static org.assertj.core.api.Assertions.assertThat;

public class WeirdnessDeletionWithMultipleSpacesTest extends WordProcessorTestSupport
{
    /* Removes an empty word before joining text. */
    @Test
    public void removesAnEmptyWordBeforeJoiningText() throws FailedActionException
    {
        Fixture fixture = new Fixture();
        Document document = fixture.processor.getCurrentDocument();

        Action
                .of(InsertStringIntoParagraphAction.class)
                .execute("foobar");
        Action
                .of(GotoPreviousCharAction.class)
                .execute();
        Action
                .of(GotoPreviousCharAction.class)
                .execute();
        Action
                .of(GotoPreviousCharAction.class)
                .execute();
        Action
                .of(SplitCurrentWordAction.class)
                .execute();
        Action
                .of(SplitCurrentWordAction.class)
                .execute();
        assertThat(document.getCursor().word()).isEqualTo(2);
        assertThat(document.getCursor().offset()).isEqualTo(1);
        assertThat(document.getParagraphs()
                .getFirst()
                .getWords()).containsExactly("foo", "", "\u0010bar");
        Action
                .of(DeletePreviousCharAction.class)
                .execute();
        assertThat(document.getParagraphs()
                .getFirst()
                .getWords()).containsExactly("foo", "bar");
    }
}
