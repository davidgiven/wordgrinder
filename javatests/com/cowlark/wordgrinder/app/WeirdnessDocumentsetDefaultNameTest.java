package com.cowlark.wordgrinder.app;

import com.cowlark.wordgrinder.app.TemplateActions.LoadDefaultTemplateAction;
import com.cowlark.wordgrinder.document.DocumentSet;
import com.cowlark.wordgrinder.ui.Action;
import org.junit.Test;

import static org.assertj.core.api.Assertions.assertThat;

public class WeirdnessDocumentsetDefaultNameTest extends WordProcessorTestSupport
{
    /* Keeps blank document sets unnamed. */
    @Test
    public void keepsBlankDocumentSetsUnnamed() throws Exception
    {
        Fixture fixture = new Fixture();
        assertThat(fixture.processor
                .getDocumentSet()
                .getFilename()).isNull();

        fixture.processor.changeDocumentSet(new DocumentSet());
        assertThat(fixture.processor
                .getDocumentSet()
                .getFilename()).isNull();

        Action
                .of(LoadDefaultTemplateAction.class)
                .execute();
        assertThat(fixture.processor
                .getDocumentSet()
                .getFilename()).isNull();
    }
}
