package com.cowlark.wordgrinder.document;

import com.cowlark.wordgrinder.nativeinterface.Display;
import org.junit.Test;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;

public final class WordRendererTest
{
    /* Style markers used by the rendering cases. */
    private static final String BOLD = Word.createStyleByte(Word.BOLD);
    private static final String UNDERLINE = Word.createStyleByte(Word.UNDERLINE);

    @Test
    public void styledDrawingUsesCodePointsAndRendererWidths()
    {
        RecordingRenderer renderer = new RecordingRenderer();
        assertThat(renderer.wordRenderer.writeStyled(5, 2, "a😀b", 0, 1, 3, 0)).isEqualTo(0);
        assertThat(renderer.glyphs)
                .containsExactly(
                        new Glyph(5, 2, 'a', 0),
                        new Glyph(6, 2, 0x1f600, Word.REVERSE),
                        new Glyph(8, 2, 'b', 0));
        assertThat(renderer.attributes).isEqualTo(0);
    }

    @Test
    public void styledDrawingBridgesMatchingUnderlinedWordsAndKeepsFinalStyle()
    {
        RecordingRenderer renderer = new RecordingRenderer();
        assertThat(renderer.wordRenderer.writeStyled(3, 0, UNDERLINE + "x", Word.UNDERLINE, -1, -1, 0))
                .isEqualTo(Word.UNDERLINE);
        assertThat(renderer.glyphs)
                .containsExactly(new Glyph(2, 0, 160, Word.UNDERLINE), new Glyph(3, 0, 'x', Word.UNDERLINE));
        assertThat(renderer.wordRenderer.writeStyled(0, 0, "x", 0, 0, 1, 0)).isEqualTo(Word.REVERSE);
        assertThat(renderer.attributes).isEqualTo(0);
    }

    /* The constructor must route default rendering to the supplied display only. */
    @Test
    public void styledDrawingUsesInjectedDisplay()
    {
        RecordingRenderer renderer = new RecordingRenderer();
        /* Draw the styled text and check the glyphs and final attributes. */
        assertThat(renderer.wordRenderer.writeStyled(5, 2, BOLD + "😀a", 0, -1, -1, 0)).isEqualTo(Word.BOLD);
        assertThat(renderer.glyphs)
                .containsExactly(new Glyph(5, 2, 0x1f600, Word.BOLD), new Glyph(7, 2, 'a', Word.BOLD));
        assertThat(renderer.attributes).isEqualTo(0);
    }

    private record Glyph(int x, int y, int codePoint, int style)
    {
    }

    /* Record display calls and expose the production renderer using that display. */
    private static final class RecordingRenderer
    {
        final List<Glyph> glyphs = new ArrayList<>();
        final WordRenderer wordRenderer;
        int attributes;

        RecordingRenderer()
        {
            Display display = mock(Display.class, invocation -> {
                throw new AssertionError("Unexpected display call: " + invocation
                        .getMethod()
                        .getName());
            });

            /* Forward the renderer calls while checking the attributes mask. */
            doAnswer(invocation -> {
                assertThat(invocation
                        .<Integer>getArgument(0)
                        .intValue()).isEqualTo(0);
                attributes = invocation.getArgument(1);
                return null;
            })
                    .when(display)
                    .dpy_setattr(anyInt(), anyInt());
            doAnswer(invocation -> {
                glyphs.add(new Glyph(invocation.getArgument(0), invocation.getArgument(1),
                        invocation.getArgument(2), attributes));
                return null;
            })
                    .when(display)
                    .dpy_writechar(anyInt(), anyInt(), anyInt());
            doAnswer(invocation -> width(invocation.getArgument(0)))
                    .when(display)
                    .getCharacterWidth(anyInt());

            /* Draw through the recording display. */
            wordRenderer = new WordRenderer(display);
        }

        /* Model combining marks and wide characters in the display. */
        private static int width(int codePoint)
        {
            if (codePoint == 0x301)
                return 0;
            return codePoint == 0x1f600 ? 2 : 1;
        }
    }
}
