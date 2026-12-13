package com.cowlark.wordgrinder.app;

import com.cowlark.wordgrinder.app.NavigationActions.GotoPreviousCharWAction;
import com.cowlark.wordgrinder.app.TypingActions.DeletePreviousCharAction;
import com.cowlark.wordgrinder.app.TypingActions.InsertStringIntoParagraphAction;
import com.cowlark.wordgrinder.app.TypingActions.SetStyleAction;
import com.cowlark.wordgrinder.app.TypingActions.SplitCurrentWordAction;
import com.cowlark.wordgrinder.document.Document;
import com.cowlark.wordgrinder.document.Word;
import com.cowlark.wordgrinder.ui.Action;
import com.cowlark.wordgrinder.ui.FailedActionException;
import org.junit.Test;

import static org.assertj.core.api.Assertions.assertThat;

public class WeirdnessCombiningWordsTest extends WordProcessorTestSupport
{
    @Test
    public void retainsStyleWhenJoiningAndSplittingWords() throws FailedActionException
    {
        Fixture fixture = new Fixture();
        Document document = fixture.processor.getCurrentDocument();

        Action
                .of(SetStyleAction.class)
                .execute("b");
        Action
                .of(InsertStringIntoParagraphAction.class)
                .execute("foo");
        Action
                .of(SplitCurrentWordAction.class)
                .execute();
        Action
                .of(SetStyleAction.class)
                .execute("o");
        Action
                .of(InsertStringIntoParagraphAction.class)
                .execute("bar");
        assertThat(document.getParagraphs()
                .getFirst()
                .getWords()).containsExactly("\u0018foo", "bar");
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
                .of(DeletePreviousCharAction.class)
                .execute();
        /* Bold on. */
        fixture.bus.flushAsyncEvents();
        assertThat(fixture.processor
                .charStyle()
                .getCurrentStyleHint()).isEqualTo(Word.BOLD);
        assertThat(document.getParagraphs()
                .getFirst()
                .getWords()).containsExactly("\u0018foo\u0010bar");
        Action
                .of(SplitCurrentWordAction.class)
                .execute();
        assertThat(document.getParagraphs()
                .getFirst()
                .getWords()).containsExactly("\u0018foo", "\u0018\u0010bar");
    }
}
