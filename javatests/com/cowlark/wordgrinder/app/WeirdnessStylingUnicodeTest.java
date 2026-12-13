package com.cowlark.wordgrinder.app;

import com.cowlark.wordgrinder.app.ApplicationActions.SetMarkAction;
import com.cowlark.wordgrinder.app.NavigationActions.GotoBeginningOfParagraphAction;
import com.cowlark.wordgrinder.app.NavigationActions.GotoEndOfParagraphAction;
import com.cowlark.wordgrinder.app.TypingActions.InsertStringIntoParagraphAction;
import com.cowlark.wordgrinder.app.TypingActions.SetStyleAction;
import com.cowlark.wordgrinder.document.Document;
import com.cowlark.wordgrinder.document.Position;
import com.cowlark.wordgrinder.ui.Action;
import org.junit.Test;

import static org.assertj.core.api.Assertions.assertThat;

public class WeirdnessStylingUnicodeTest extends WordProcessorTestSupport
{
    /* Applies overlapping styles using UTF-16 offsets. */
    @Test
    public void appliesOverlappingStylesUsingUtf16Offsets() throws Exception
    {
        Fixture fixture = new Fixture();
        Document document = fixture.processor.getCurrentDocument();
        Action
                .of(InsertStringIntoParagraphAction.class)
                .execute("123←→456");

        document.setMark(new Position(0, 0, 6));
        document.setCursor(document.getCursor().withOffset(1));
        Action
                .of(SetStyleAction.class)
                .execute("b");
        assertThat(document.getParagraphs()
                .getFirst()
                .getWords()).containsExactly("1\u001823←→4\u001056");

        document.setMark(new Position(0, 0, 9));
        document.setCursor(document.getCursor().withOffset(3));
        Action
                .of(SetStyleAction.class)
                .execute("u");
        assertThat(document.getParagraphs()
                .getFirst()
                .getWords()).containsExactly("1\u00182\u001a3←→4\u00125\u00106");

        Action
                .of(GotoBeginningOfParagraphAction.class)
                .execute();
        Action
                .of(SetMarkAction.class)
                .execute();
        Action
                .of(GotoEndOfParagraphAction.class)
                .execute();
        assertThat(document.getMark().offset()).isZero();
        assertThat(document.getCursor().offset()).isEqualTo(12);
        Action
                .of(SetStyleAction.class)
                .execute("i");
        assertThat(document.getCursor().offset()).isEqualTo(13);
        assertThat(document.getParagraphs()
                .getFirst()
                .getWords()).containsExactly("\u00111\u00192\u001b3←→4\u00135\u00116");
    }
}
