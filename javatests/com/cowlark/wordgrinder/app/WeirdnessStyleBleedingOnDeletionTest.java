package com.cowlark.wordgrinder.app;

import com.cowlark.wordgrinder.app.NavigationActions.GotoBeginningOfParagraphAction;
import com.cowlark.wordgrinder.app.NavigationActions.GotoNextCharWAction;
import com.cowlark.wordgrinder.app.TypingActions.DeleteNextCharAction;
import com.cowlark.wordgrinder.app.TypingActions.InsertStringIntoParagraphAction;
import com.cowlark.wordgrinder.app.TypingActions.SetStyleAction;
import com.cowlark.wordgrinder.document.Document;
import com.cowlark.wordgrinder.document.Position;
import com.cowlark.wordgrinder.ui.Action;
import com.cowlark.wordgrinder.ui.FailedActionException;
import org.junit.Test;

import static org.assertj.core.api.Assertions.assertThat;

public class WeirdnessStyleBleedingOnDeletionTest extends WordProcessorTestSupport
{
    @Test
    public void keepsTheFollowingTextUnstyled() throws FailedActionException
    {
        Fixture fixture = new Fixture();
        Document document = fixture.processor.getCurrentDocument();


        /* See https://github.com/davidgiven/wordgrinder/issues/206 */
        Action
                .of(SetStyleAction.class)
                .execute("i");
        Action
                .of(InsertStringIntoParagraphAction.class)
                .execute("foo");
        Action
                .of(SetStyleAction.class)
                .execute("o");
        Action
                .of(InsertStringIntoParagraphAction.class)
                .execute("bar");
        assertThat(document.paragraphs
                .getFirst()
                .words()).containsExactly("\u0011foo\u0010bar");
        Action
                .of(GotoBeginningOfParagraphAction.class)
                .execute();
        Action
                .of(GotoNextCharWAction.class)
                .execute();
        Action
                .of(GotoNextCharWAction.class)
                .execute();
        Action
                .of(GotoNextCharWAction.class)
                .execute();
        assertThat(new Position(document.cursorParagraph, document.cursorWord, document.cursorOffset))
                .isEqualTo(new Position(0, 0, 4));
        Action
                .of(DeleteNextCharAction.class)
                .execute();
        assertThat(document.paragraphs
                .getFirst()
                .words()).containsExactly("\u0011foo\u0010ar");
    }
}
