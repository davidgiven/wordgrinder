package com.cowlark.wordgrinder.app;

import com.cowlark.wordgrinder.app.NavigationActions.GotoBeginningOfLineAction;
import com.cowlark.wordgrinder.app.NavigationActions.GotoNextWordAction;
import com.cowlark.wordgrinder.app.TypingActions.InsertStringIntoParagraphAction;
import com.cowlark.wordgrinder.document.Document;
import com.cowlark.wordgrinder.document.Position;
import com.cowlark.wordgrinder.ui.Action;
import com.cowlark.wordgrinder.ui.FailedActionException;
import org.junit.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

public class WeirdnessWordRightToLastWordInDocTest extends WordProcessorTestSupport
{
    /* Stops at the last word end. */
    @Test
    public void stopsAtTheLastWordEnd() throws FailedActionException
    {
        Fixture fixture = new Fixture();
        Document document = fixture.processor.getCurrentDocument();

        document.wrap(80);
        Action
                .of(InsertStringIntoParagraphAction.class)
                .execute("foo bar baz");
        assertThat(document.paragraphs).hasSize(1);
        Action
                .of(GotoBeginningOfLineAction.class)
                .execute();
        Action
                .of(GotoNextWordAction.class)
                .execute();
        Action
                .of(GotoNextWordAction.class)
                .execute();
        assertThatThrownBy(() -> Action
                .of(GotoNextWordAction.class)
                .execute()).isInstanceOf(FailedActionException.class);
        assertThat(new Position(document.cursorParagraph, document.cursorWord, document.cursorOffset))
                .isEqualTo(new Position(0, 2, 3));
    }
}
