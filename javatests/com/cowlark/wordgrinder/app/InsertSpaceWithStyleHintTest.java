package com.cowlark.wordgrinder.app;

import com.cowlark.wordgrinder.app.NavigationActions.GotoNextCharWAction;
import com.cowlark.wordgrinder.app.NavigationActions.GotoPreviousCharWAction;
import com.cowlark.wordgrinder.app.TypingActions.InsertStringIntoWordAction;
import com.cowlark.wordgrinder.app.TypingActions.SetStyleAction;
import com.cowlark.wordgrinder.app.TypingActions.SplitCurrentWordAction;
import com.cowlark.wordgrinder.document.Document;
import com.cowlark.wordgrinder.ui.Action;
import com.cowlark.wordgrinder.ui.FailedActionException;
import org.junit.Test;

import static org.assertj.core.api.Assertions.assertThat;

public class InsertSpaceWithStyleHintTest extends WordProcessorTestSupport
{
    @Test
    public void togglesStyleBeforeTypingSpace() throws FailedActionException
    {
        Fixture fixture = new Fixture();
        Document document = fixture.processor.getCurrentDocument();


        /* Make sure that toggling the style hint just before typing a space works correctly. */
        Action
                .of(SetStyleAction.class)
                .execute("b");
        Action
                .of(InsertStringIntoWordAction.class)
                .execute("foo");
        assertThat(document.getParagraphs()
                .getFirst()
                .getWords()).containsExactly("\u0018foo");
        Action
                .of(SetStyleAction.class)
                .execute("b");
        Action
                .of(SplitCurrentWordAction.class)
                .execute();
        Action
                .of(InsertStringIntoWordAction.class)
                .execute("bar");
        assertThat(document.getParagraphs()
                .getFirst()
                .getWords()).containsExactly("\u0018foo", "bar");
        Action
                .of(SetStyleAction.class)
                .execute("b");
        Action
                .of(SplitCurrentWordAction.class)
                .execute();
        Action
                .of(GotoPreviousCharWAction.class)
                .execute();
        fixture.bus.flushAsyncEvents();
        Action
                .of(GotoNextCharWAction.class)
                .execute();
        fixture.bus.flushAsyncEvents();
        Action
                .of(InsertStringIntoWordAction.class)
                .execute("baz");
        assertThat(document.getParagraphs()
                .getFirst()
                .getWords()).containsExactly("\u0018foo", "bar", "baz");
    }
}
