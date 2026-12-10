package com.cowlark.wordgrinder.app;

import com.cowlark.wordgrinder.app.NavigationActions.GotoBeginningOfDocumentAction;
import com.cowlark.wordgrinder.app.NavigationActions.GotoNextCharWAction;
import com.cowlark.wordgrinder.app.NavigationActions.GotoNextLineAction;
import com.cowlark.wordgrinder.app.NavigationActions.GotoPreviousCharWAction;
import com.cowlark.wordgrinder.app.TypingActions.InsertStringIntoParagraphAction;
import com.cowlark.wordgrinder.app.TypingActions.SetStyleAction;
import com.cowlark.wordgrinder.app.TypingActions.SplitCurrentParagraphAction;
import com.cowlark.wordgrinder.document.Document;
import com.cowlark.wordgrinder.ui.Action;
import com.cowlark.wordgrinder.ui.FailedActionException;
import org.junit.Test;

import static org.assertj.core.api.Assertions.assertThat;

public class LineDownIntoStyleTest extends WordProcessorTestSupport
{
    @Test
    public void movesToTheBeginningOfAStyledLine() throws FailedActionException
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
                .of(SetStyleAction.class)
                .execute("b");
        Action
                .of(InsertStringIntoParagraphAction.class)
                .execute("67890");
        Action
                .of(GotoPreviousCharWAction.class)
                .execute();

        /* GotoPrevious/NextLine won't work without this. */
        document.wrap(80);
        fixture.bus.flushAsyncEvents();
        Action
                .of(GotoBeginningOfDocumentAction.class)
                .execute();
        assertThat(document.getCursor().paragraph()).isEqualTo(0);
        assertThat(document.getCursor().word()).isEqualTo(0);
        assertThat(document.getCursor().offset()).isEqualTo(0);
        fixture.bus.flushAsyncEvents();
        assertThat(fixture.processor
                .charStyle()
                .getCurrentStyleHint()).isZero();
        Action
                .of(GotoNextLineAction.class)
                .execute();
        assertThat(document.getCursor().paragraph()).isEqualTo(1);
        assertThat(document.getCursor().word()).isEqualTo(0);
        assertThat(document.getCursor().offset()).isEqualTo(0);
        fixture.bus.flushAsyncEvents();
        assertThat(fixture.processor
                .charStyle()
                .getCurrentStyleHint()).isZero();
        Action
                .of(GotoNextCharWAction.class)
                .execute();
        fixture.bus.flushAsyncEvents();
        Action
                .of(GotoPreviousCharWAction.class)
                .execute();
        assertThat(document.getCursor().paragraph()).isEqualTo(1);
        assertThat(document.getCursor().word()).isEqualTo(0);
        assertThat(document.getCursor().offset()).isEqualTo(0);
        fixture.bus.flushAsyncEvents();
        assertThat(fixture.processor
                .charStyle()
                .getCurrentStyleHint()).isZero();
    }
}
