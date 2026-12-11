package com.cowlark.wordgrinder.importer;

import com.cowlark.wordgrinder.document.WordRenderer;
import com.cowlark.wordgrinder.eventbus.EventBus;
import com.cowlark.wordgrinder.nativeinterface.Screen;
import com.cowlark.wordgrinder.utils.Injector;
import org.junit.After;
import org.junit.Before;
import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;

import static org.mockito.Mockito.mock;

/**
 * Shared paragraph injector setup for the importer tests.
 */
public abstract class ImporterTestFixture
{
    /* Supply the same UTF-8 bytes as an imported text file. */
    protected static ByteArrayInputStream utf8(String text)
    {
        return new ByteArrayInputStream(text.getBytes(StandardCharsets.UTF_8));
    }

    /* Construct paragraphs without a terminal. */
    @Before
    public void bindParagraphDependencies()
    {
        Injector.resetForTesting();
        Injector.bindInstance(Screen.class, mock(Screen.class));
        Injector.bindInstance(WordRenderer.class, mock(WordRenderer.class));
        Injector.bindInstance(EventBus.class, new EventBus());
    }

    @After
    public void resetInjector()
    {
        Injector.resetForTesting();
    }
}
