package com.cowlark.wordgrinder.app;

import com.cowlark.wordgrinder.document.DocumentSet;
import org.junit.Test;

import static org.assertj.core.api.Assertions.assertThat;

public class WeirdnessGlobalsAppliedOnStartupTest extends WordProcessorTestSupport
{
    /* Applies global style settings when changing document sets. */
    @Test
    public void appliesGlobalStyleSettingsWhenChangingDocumentSets() throws Exception
    {
        Fixture fixture = new Fixture();
        fixture.settings.lookandfeel.denseparagraphs = false;
        fixture.processor.changeDocumentSet(new DocumentSet());
        assertThat(fixture.processor
                .getDocumentStyles()
                .get("P")
                .above()).isEqualTo(1);

        fixture.settings.lookandfeel.denseparagraphs = true;
        fixture.processor.changeDocumentSet(new DocumentSet());
        assertThat(fixture.processor
                .getDocumentStyles()
                .get("P")
                .above()).isZero();
    }
}
