package com.cowlark.wordgrinder.document;

import com.cowlark.wordgrinder.eventbus.DrawWordEvent;
import com.cowlark.wordgrinder.eventbus.EventBus;
import com.cowlark.wordgrinder.nativeinterface.Display;
import com.cowlark.wordgrinder.nativeinterface.Screen;
import com.cowlark.wordgrinder.utils.Injector;
import org.junit.Test;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.fail;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;

/**
 * Verifies paragraph line rendering and mutable DrawWord events without native code.
 */
public class ParagraphRenderTest
{
    /* Wrapped positions and Unicode cell widths control drawing of the requested line only. */
    @Test
    public void rendersOneLineAtItsWrappedPositions()
    {
        Drawing drawing = new Drawing();
        Paragraph paragraph = drawing.paragraph("P", "界", "a", "😀");
        Paragraph.WrapData layout = paragraph.wrap(6, false);
        paragraph.renderLine(layout
                .lines()
                .get(0), 5, 7, false, 0);
        assertThat(drawing.glyphs).containsExactly(new Glyph(5, 7, '界', 0), new Glyph(8, 7, 'a', 0));
        drawing.glyphs.clear();
        paragraph.renderLine(layout
                .lines()
                .get(1), 5, 8, false, 0);
        assertThat(drawing.glyphs).containsExactly(new Glyph(5, 8, 0x1f600, 0));
        assertThat(drawing.attributes).isEqualTo(0);
    }

    /* Highlight a supplementary character on a later wrapped line using UTF-16 endpoints. */
    @Test
    public void marksPartOfOneWordOnALaterLine()
    {
        Drawing drawing = new Drawing();
        Paragraph paragraph = drawing.paragraph("P", "long", "a😀b");
        Paragraph.Line line = paragraph
                .wrap(7, false)
                .lines()
                .get(1);
        List<String> events = new ArrayList<>();
        drawing.events.addEventListener(DrawWordEvent.class, event -> events.add(event.word));

        paragraph.renderMarkedLine(line, 3, 4, 0, 0, new Position(0, 1, 1),
                new Position(0, 1, 3));
        assertThat(events).containsExactly("a😀b");
        assertThat(drawing.glyphs)
                .containsExactly(new Glyph(3, 4, 'a', 0), new Glyph(4, 4, 0x1f600, Word.REVERSE),
                        new Glyph(6, 4, 'b', 0));
    }

    /* Highlight a selection across the inter-word space and into the next paragraph. */
    @Test
    public void marksAcrossWordsAndParagraphs()
    {
        Drawing drawing = new Drawing();
        Paragraph first = drawing.paragraph("P", "ab", "cd");
        Paragraph last = drawing.paragraph("P", "ef");
        Position start = new Position(0, 0, 1);
        Position end = new Position(1, 0, 1);

        first.renderMarkedLine(first
                .wrap(80, false)
                .lines()
                .get(0), 0, 0, 0, 0, start, end);
        last.renderMarkedLine(last
                .wrap(80, false)
                .lines()
                .get(0), 0, 1, 0, 1, start, end);
        assertThat(drawing.glyphs)
                .containsExactly(new Glyph(0, 0, 'a', 0), new Glyph(1, 0, 'b', Word.REVERSE),
                        new Glyph(2, 0, 160, Word.REVERSE), new Glyph(3, 0, 'c', Word.REVERSE),
                        new Glyph(4, 0, 'd', Word.REVERSE), new Glyph(0, 1, 'e', Word.REVERSE),
                        new Glyph(1, 1, 'f', 0));
    }

    /* Heading markup is applied afresh to every word, alongside embedded word styles. */
    @Test
    public void appliesLuaHeadingMarkup()
    {
        String[] styles = {"H1", "H2", "H3", "H4", "P", "unknown"};
        int[] expected = {Word.ITALIC | Word.BRIGHT | Word.BOLD | Word.UNDERLINE,
                Word.BRIGHT | Word.BOLD | Word.UNDERLINE,
                Word.ITALIC | Word.BRIGHT | Word.BOLD,
                Word.BRIGHT | Word.BOLD,
                0,
                0};
        for (int i = 0; i < styles.length; i++)
        {
            Drawing drawing = new Drawing();
            Paragraph paragraph =
                    drawing.paragraph(styles[i], Word.createStyleByte(Word.REVERSE) + "a");
            paragraph.renderLine(paragraph
                            .wrap(80, false)
                            .lines()
                            .get(0), 0, 0, false,
                    DocumentStyle
                            .builder(styles[i], styles[i])
                            .build()
                            .cstyle());
            assertThat(drawing.glyphs).containsExactly(new Glyph(0, 0, 'a', expected[i] | Word.REVERSE));
            assertThat(drawing.attributes).isEqualTo(0);
        }
    }

    /* Event mutations affect rendering, but not the immutable words or precomputed positions. */
    @Test
    public void honoursDrawWordMutationsAndStyleCarry()
    {
        Drawing drawing = new Drawing();
        Paragraph paragraph = drawing.paragraph("P", "a", "b", "c");
        List<String> payloads = new ArrayList<>();
        drawing.events.addEventListener(
                DrawWordEvent.class, event -> {
                    payloads.add(
                            event.word + ":" + event.oldStyle + ":" + event.currentStyle + ":" +
                                    event.firstWord);
                    if (event.word.equals("a"))
                    {
                        event.word = "A";
                        event.currentStyle = Word.UNDERLINE;
                    }
                    else if (event.word.equals("b"))
                    {
                        event.word = Word.createStyleByte(Word.UNDERLINE) + "B";
                        event.oldStyle = 0;
                    }
                });
        Paragraph.WrapData layout = paragraph.wrap(80, false);
        paragraph.renderLine(layout
                .lines()
                .get(0), 10, 2, true, 0);
        assertThat(payloads).containsExactly("a:0:0:true", "b:2:0:false", "c:2:0:true");
        assertThat(drawing.glyphs)
                .containsExactly(
                        new Glyph(10, 2, 'A', Word.UNDERLINE),
                        new Glyph(12, 2, 'B', Word.UNDERLINE),
                        new Glyph(14, 2, 'c', 0));
        assertThat(paragraph.getWords()).containsExactly("a", "b", "c");
        assertThat(paragraph.wrap(80, false)).isSameAs(layout);
    }

    /* Suppressing DrawWord leaves all listener changes disabled without changing line placement. */
    @Test
    public void canSuppressDrawWordEvents()
    {
        Drawing drawing = new Drawing();
        drawing.events.addEventListener(DrawWordEvent.class, event -> fail("DrawWord is disabled"));
        Paragraph paragraph = drawing.paragraph("P", "a", "b");
        paragraph.renderLine(paragraph
                .wrap(80, false)
                .lines()
                .get(0), 3, 4, false, 0);
        assertThat(drawing.glyphs).containsExactly(new Glyph(3, 4, 'a', 0), new Glyph(5, 4, 'b', 0));
    }

    /* Consecutive underlined words bridge their intervening space, but new lines reset carry. */
    @Test
    public void bridgesWordStylesButResetsAtEachLine()
    {
        Drawing drawing = new Drawing();
        String underlined = Word.createStyleByte(Word.UNDERLINE);
        Paragraph paragraph =
                drawing.paragraph("P", underlined + "a", underlined + "b", underlined + "c");
        Paragraph.WrapData layout = paragraph.wrap(6, false);
        paragraph.renderLine(layout
                .lines()
                .get(0), 0, 0, false, 0);
        paragraph.renderLine(layout
                .lines()
                .get(1), 0, 1, false, 0);
        assertThat(drawing.glyphs)
                .containsExactly(
                        new Glyph(0, 0, 'a', Word.UNDERLINE),
                        new Glyph(1, 0, 160, Word.UNDERLINE),
                        new Glyph(2, 0, 'b', Word.UNDERLINE),
                        new Glyph(0, 1, 'c', Word.UNDERLINE));
    }

    /* Rendering needs layout first; an empty wrapped line emits no glyphs or events. */
    @Test
    public void requiresWrappingAndAcceptsEmptyLines()
    {
        Drawing drawing = new Drawing();
        Paragraph paragraph = drawing.paragraph("P", "long");
        Paragraph.Line empty = new Paragraph.Line(0, com.google.common.collect.ImmutableList.of());
        assertThatExceptionOfType(IllegalStateException.class).isThrownBy(() -> paragraph.renderLine(empty,
                0,
                0,
                false,
                0));
        drawing.events.addEventListener(DrawWordEvent.class, event -> fail("The line is empty"));
        paragraph.renderLine(paragraph
                .wrap(2, false)
                .lines()
                .get(0), 0, 0, true, 0);
        assertThat(drawing.glyphs).isEmpty();
    }

    /* Record glyphs with their final display attributes. */
    private record Glyph(int x, int y, int codePoint, int attributes)
    {
    }

    /* Adapt the existing renderer and screen interfaces to deterministic test metrics. */
    private static final class Drawing
    {
        final List<Glyph> glyphs = new ArrayList<>();
        final EventBus events = new EventBus();
        final Screen screen = createScreen();
        final Display display = createDisplay();
        int attributes;

        /* Supplementary and East Asian characters occupy two cells in these fixtures. */
        private static int width(int cp)
        {
            return cp == 0x1f600 || cp == '界' ? 2 : cp == 0x301 ? 0 : 1;
        }

        /* Measure printable characters using the same widths as the display. */
        private Screen createScreen()
        {
            Screen backend = mock(Screen.class, invocation -> {
                throw new AssertionError("Unexpected screen operation: " + invocation
                        .getMethod()
                        .getName());
            });
            doAnswer(invocation -> invocation
                    .<String>getArgument(0)
                    .codePoints()
                    .filter(cp -> !Character.isISOControl(cp))
                    .map(Drawing::width)
                    .sum())
                    .when(backend)
                    .getStringWidth(anyString());
            return backend;
        }

        /* Capture the glyphs and attributes used by the word renderer. */
        private Display createDisplay()
        {
            Display backend = mock(Display.class, invocation -> {
                throw new AssertionError("Unexpected display call: " + invocation
                        .getMethod()
                        .getName());
            });
            doAnswer(invocation -> {
                attributes = (attributes & invocation.<Integer>getArgument(0))
                        | invocation.<Integer>getArgument(1);
                return null;
            })
                    .when(backend)
                    .dpy_setattr(anyInt(), anyInt());
            doAnswer(invocation -> {
                glyphs.add(new Glyph(invocation.getArgument(0), invocation.getArgument(1),
                        invocation.getArgument(2), attributes));
                return null;
            })
                    .when(backend)
                    .dpy_writechar(anyInt(), anyInt(), anyInt());
            doAnswer(invocation -> width(invocation.getArgument(0)))
                    .when(backend)
                    .getCharacterWidth(anyInt());
            return backend;
        }

        /* Give every paragraph the same renderer and shared listener registrations. */
        Paragraph paragraph(String style, String... words)
        {
            Injector.bindInstance(Screen.class, screen);
            Injector.bindInstance(WordRenderer.class, new WordRenderer(display));
            Injector.bindInstance(EventBus.class, events);
            return Paragraph
                    .builder()
                    .setDocumentStyle(style)
                    .setWords(words)
                    .build();
        }
    }
}
