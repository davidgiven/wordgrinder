package com.cowlark.wordgrinder.app;

import com.cowlark.wordgrinder.document.Document;
import com.cowlark.wordgrinder.document.DocumentSet;
import org.junit.Test;

import static org.assertj.core.api.Assertions.assertThat;

public class WeirdnessDocumentRenameTest extends WordProcessorTestSupport
{
    /* Updates the selected document and its index. */
    @Test
    public void updatesTheSelectedDocumentAndItsIndex() throws Exception
    {
        Fixture fixture = new Fixture();
        DocumentSet ds = fixture.processor.getDocumentSet();
        Document current = ds.getCurrentDocument();
        assertThat(current.getName()).isEqualTo("main");

        fixture.keys("KEY_ESCAPE", "f", "d", "r", "KEY_^U", "new", "KEY_RETURN", "KEY_ESCAPE");
        fixture.run();

        assertThat(ds.getCurrentDocument()).isSameAs(current);
        assertThat(current.getName()).isEqualTo("new");
        assertThat(ds.findDocument("new")).contains(current);
        assertThat(ds.findDocument("main")).isEmpty();
    }
}
