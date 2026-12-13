package com.cowlark.wordgrinder.app;

import com.cowlark.wordgrinder.app.NavigationActions.GotoEndOfLineAction;
import com.cowlark.wordgrinder.app.TypingActions.InsertStringIntoParagraphAction;
import com.cowlark.wordgrinder.document.Document;
import com.cowlark.wordgrinder.ui.Action;
import com.cowlark.wordgrinder.ui.FailedActionException;
import org.junit.Test;

import static org.assertj.core.api.Assertions.assertThat;

public class WeirdnessEndOfLinesTest extends WordProcessorTestSupport
{
    /* Inserts at the end of the last wrapped line. */
    @Test
    public void insertsAtTheEndOfTheLastWrappedLine() throws FailedActionException
    {
        Fixture fixture = new Fixture();
        Document document = fixture.processor.getCurrentDocument();

        document.wrap(80);
        Action
                .of(InsertStringIntoParagraphAction.class)
                .execute("can change the font (the default one is pretty ugly; I recommend Consolas)"
                        + " and switch in and out of full-screen mode.");
        assertThat(document.getParagraphs()).hasSize(1);

        /* Stay on the final wrapped line before going to its end. */
        Action
                .of(GotoEndOfLineAction.class)
                .execute();
        Action
                .of(InsertStringIntoParagraphAction.class)
                .execute("!");
        assertThat(document.getParagraphs()
                .getFirst()
                .getWords()).containsExactly("can", "change", "the", "font",
                "(the", "default", "one", "is", "pretty", "ugly;", "I", "recommend", "Consolas)",
                "and", "switch", "in", "and", "out", "of", "full-screen", "mode.!");
    }
}
