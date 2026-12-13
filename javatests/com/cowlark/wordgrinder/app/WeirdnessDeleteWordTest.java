package com.cowlark.wordgrinder.app;

import com.cowlark.wordgrinder.app.ApplicationActions.SetMarkAction;
import com.cowlark.wordgrinder.app.NavigationActions.GotoPreviousCharWAction;
import com.cowlark.wordgrinder.app.TypingActions.DeletePreviousCharAction;
import com.cowlark.wordgrinder.app.TypingActions.DeleteWordAction;
import com.cowlark.wordgrinder.app.TypingActions.DeleteWordLeftOfCursorAction;
import com.cowlark.wordgrinder.app.TypingActions.InsertStringIntoParagraphAction;
import com.cowlark.wordgrinder.document.Document;
import com.cowlark.wordgrinder.ui.Action;
import com.cowlark.wordgrinder.ui.FailedActionException;
import org.junit.Test;

import static org.assertj.core.api.Assertions.assertThat;

public class WeirdnessDeleteWordTest extends WordProcessorTestSupport
{
    /* Deletes words across word boundaries. */
    @Test
    public void deletesWordsAcrossWordBoundaries() throws FailedActionException
    {
        Fixture fixture = new Fixture();
        Document document = fixture.processor.getCurrentDocument();

        Action
                .of(SetMarkAction.class)
                .execute();
        Action
                .of(InsertStringIntoParagraphAction.class)
                .execute("foo bar baz");
        assertThat(document.getParagraphs()
                .getFirst()
                .getWords()).containsExactly("foo", "bar", "baz");
        Action
                .of(DeleteWordLeftOfCursorAction.class)
                .execute();
        assertThat(document.getParagraphs()
                .getFirst()
                .getWords()).containsExactly("foo", "bar", "");
        Action
                .of(DeletePreviousCharAction.class)
                .execute();
        assertThat(document.getParagraphs()
                .getFirst()
                .getWords()).containsExactly("foo", "bar");
        Action
                .of(GotoPreviousCharWAction.class)
                .execute();
        Action
                .of(DeleteWordLeftOfCursorAction.class)
                .execute();
        assertThat(document.getParagraphs()
                .getFirst()
                .getWords()).containsExactly("foo", "r");
        Action
                .of(DeletePreviousCharAction.class)
                .execute();
        assertThat(document.getParagraphs()
                .getFirst()
                .getWords()).containsExactly("foor");
        Action
                .of(DeleteWordAction.class)
                .execute();
        assertThat(document.getParagraphs()
                .getFirst()
                .getWords()).containsExactly("");
    }
}
