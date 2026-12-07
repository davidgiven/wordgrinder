package com.cowlark.wordgrinder.app;

import com.cowlark.wordgrinder.app.NavigationActions.GotoPreviousCharWAction;
import com.cowlark.wordgrinder.app.NavigationActions.GotoPreviousLineAction;
import com.cowlark.wordgrinder.app.TypingActions.InsertStringIntoParagraphAction;
import com.cowlark.wordgrinder.app.TypingActions.SplitCurrentParagraphAction;
import com.cowlark.wordgrinder.document.Document;
import com.cowlark.wordgrinder.ui.Action;
import com.cowlark.wordgrinder.ui.FailedActionException;
import org.junit.Test;

import static org.assertj.core.api.Assertions.assertThat;

public class LineUpTest extends WordProcessorTestSupport
{
    @Test
    public void preservesColumnWhenMovingUp() throws FailedActionException
    {
        Fixture fixture = new Fixture();
        Document document = fixture.processor.getCurrentDocument();

        Action
                .of(InsertStringIntoParagraphAction.class)
                .execute("12345");
        Action
                .of(SplitCurrentParagraphAction.class)
                .execute();
        Action
                .of(InsertStringIntoParagraphAction.class)
                .execute("67890");
        Action
                .of(GotoPreviousCharWAction.class)
                .execute();

        /* GotoPrevious/NextLine won't work without this. */
        document.wrap(80);
        assertThat(document.cursorParagraph).isEqualTo(1);
        assertThat(document.cursorOffset).isEqualTo(4);
        Action
                .of(GotoPreviousLineAction.class)
                .execute();
        assertThat(document.cursorParagraph).isEqualTo(0);
        assertThat(document.cursorOffset).isEqualTo(4);
    }
}
