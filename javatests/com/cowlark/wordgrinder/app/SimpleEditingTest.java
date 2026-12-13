package com.cowlark.wordgrinder.app;

import com.cowlark.wordgrinder.app.NavigationActions.GotoBeginningOfWordAction;
import com.cowlark.wordgrinder.app.NavigationActions.GotoEndOfWordAction;
import com.cowlark.wordgrinder.app.TypingActions.DeletePreviousCharAction;
import com.cowlark.wordgrinder.app.TypingActions.DeleteWordAction;
import com.cowlark.wordgrinder.app.TypingActions.InsertStringIntoParagraphAction;
import com.cowlark.wordgrinder.app.TypingActions.SplitCurrentParagraphAction;
import com.cowlark.wordgrinder.app.TypingActions.SplitCurrentWordAction;
import com.cowlark.wordgrinder.document.Document;
import com.cowlark.wordgrinder.ui.Action;
import com.cowlark.wordgrinder.ui.FailedActionException;
import org.junit.Test;

import static org.assertj.core.api.Assertions.assertThat;

public class SimpleEditingTest extends WordProcessorTestSupport
{
    /* Joins splits and deletes words. */
    @Test
    public void joinsSplitsAndDeletesWords() throws FailedActionException
    {
        Fixture fixture = new Fixture();
        Document document = fixture.processor.getCurrentDocument();

        Action
                .of(InsertStringIntoParagraphAction.class)
                .execute("foo");
        assertThat(document.getParagraphs()).hasSize(1);
        assertThat(document.getParagraphs()
                .getFirst()
                .getWords()).hasSize(1);
        assertThat(document.getParagraphs()
                .getFirst()
                .getWords()).containsExactly("foo");
        Action
                .of(DeletePreviousCharAction.class)
                .execute();
        assertThat(document.getParagraphs()
                .getFirst()
                .getWords()).containsExactly("fo");
        Action
                .of(InsertStringIntoParagraphAction.class)
                .execute("o bar");
        assertThat(document.getParagraphs()).hasSize(1);
        assertThat(document.getParagraphs()
                .getFirst()
                .getWords()).containsExactly("foo", "bar");
        Action
                .of(GotoBeginningOfWordAction.class)
                .execute();
        Action
                .of(DeletePreviousCharAction.class)
                .execute();
        assertThat(document.getParagraphs()).hasSize(1);
        assertThat(document.getParagraphs()
                .getFirst()
                .getWords()).hasSize(1);
        assertThat(document.getParagraphs()
                .getFirst()
                .getWords()).containsExactly("foobar");
        assertThat(document.getCursor().paragraph()).isEqualTo(0);
        assertThat(document.getCursor().word()).isEqualTo(0);
        assertThat(document.getCursor().offset()).isEqualTo(3);
        Action
                .of(SplitCurrentWordAction.class)
                .execute();
        assertThat(document.getParagraphs()).hasSize(1);
        assertThat(document.getParagraphs()
                .getFirst()
                .getWords()).containsExactly("foo", "\u0010bar");
        Action
                .of(GotoBeginningOfWordAction.class)
                .execute();
        Action
                .of(DeletePreviousCharAction.class)
                .execute();
        Action
                .of(SplitCurrentParagraphAction.class)
                .execute();
        assertThat(document.getParagraphs()).hasSize(2);
        assertThat(document.getParagraphs()
                .getFirst()
                .getWords()).containsExactly("foo");
        assertThat(document.getParagraphs()
                .get(1)
                .getWords()).containsExactly("\u0010bar");
        Action
                .of(InsertStringIntoParagraphAction.class)
                .execute("o bar");
        Action
                .of(GotoEndOfWordAction.class)
                .execute();
        Action
                .of(DeleteWordAction.class)
                .execute();
        assertThat(document.getCursor().word()).isEqualTo(0);
        assertThat(document.getCursor().offset()).isEqualTo(1);
        assertThat(document.getParagraphs()
                .get(1)
                .getWords()).containsExactly("o");
    }
}
