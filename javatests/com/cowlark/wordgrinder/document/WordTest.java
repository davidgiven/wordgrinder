package com.cowlark.wordgrinder.document;

import com.cowlark.wordgrinder.nativeinterface.Display;
import org.junit.Test;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;

public final class WordTest
{
    private static final String BOLD = Word.createStyleByte(Word.BOLD);
    private static final String NORMAL = Word.createStyleByte(0);
    private static final String UNDERLINE = Word.createStyleByte(Word.UNDERLINE);

    @Test
    public void parseWordReportsTextRunsWithDefaultStyles()
    {
        assertThat(Word.parseWord("a😀" + BOLD + "é" + NORMAL + "界", Word.BRIGHT))
                .containsExactly(
                        new Word.StyledRun(Word.BRIGHT, "a😀"),
                        new Word.StyledRun(Word.BRIGHT | Word.BOLD, "é"),
                        new Word.StyledRun(Word.BRIGHT, "界"));
    }

    @Test
    public void parsingSkipsEmptyRunsAndTrailingControls()
    {
        assertThat(Word.parseWord("", 0)).isEmpty();
        assertThat(Word.parseWord(BOLD + NORMAL, 0)).isEmpty();
        assertThat(Word.parseWord(BOLD + UNDERLINE + "x" + NORMAL, 0))
                .containsExactly(new Word.StyledRun(Word.UNDERLINE, "x"));
        List<String> calls = new ArrayList<>();
        Word.parseWord(BOLD + "hello", 0, (style, text) -> calls.add(style + ":" + text));
        assertThat(calls).containsExactly(Word.BOLD + ":hello");
    }

    @Test
    public void getWordTextRemovesStylesWithoutLosingUnicodeOrEndingAtNul()
    {
        assertThat(Word.getWordText(BOLD + "é😀\0界a\u0301" + NORMAL)).isEqualTo("é😀界a\u0301");
        assertThat(Word.getWordText("a\u0085b")).isEqualTo("ab");
        assertThat(Word.getWordText(BOLD)).isEqualTo("");
    }

    @Test
    public void nextCharacterUsesUtf16OffsetsAndSkipsStylePrefixes()
    {
        String word = BOLD + "😀é" + NORMAL;
        assertThat(Word.nextCharInWord(word, 0)).isEqualTo(3);
        assertThat(Word.nextCharInWord(word, 1)).isEqualTo(3);
        assertThat(Word.nextCharInWord(word, 3)).isEqualTo(4);
        assertThat(Word.nextCharInWord(word, 4)).isEqualTo(-1);
        assertThat(Word.nextCharInWord(word, word.length())).isEqualTo(-1);
        assertThat(Word.nextCharInWord("", 0)).isEqualTo(-1);
    }

    @Test
    public void previousCharacterIncludesStylePrefixAndSkipsTrailingControls()
    {
        String word = "a" + BOLD + "😀" + NORMAL;
        assertThat(Word.prevCharInWord(word, word.length())).isEqualTo(1);
        assertThat(Word.prevCharInWord(word, 4)).isEqualTo(1);
        assertThat(Word.prevCharInWord(word, 1)).isEqualTo(0);
        assertThat(Word.prevCharInWord(word, 0)).isEqualTo(-1);
        assertThat(Word.prevCharInWord(BOLD + NORMAL, 2)).isEqualTo(-1);
    }

    @Test
    public void navigationTreatsCombiningCharactersAsSeparateCodePoints()
    {
        assertThat(Word.nextCharInWord("a\u0301", 0)).isEqualTo(1);
        assertThat(Word.nextCharInWord("a\u0301", 1)).isEqualTo(2);
        assertThat(Word.prevCharInWord("a\u0301", 2)).isEqualTo(1);
    }

    @Test
    public void getStyleUsesControlsStrictlyBeforeOffset()
    {
        assertThat(Word.getStyleFromWord("foo", 0)).isEqualTo(0);
        assertThat(Word.getStyleFromWord("\u0011foo", 1)).isEqualTo(Word.ITALIC);
        assertThat(Word.getStyleFromWord("\u0011f" + NORMAL + "oo", 3)).isEqualTo(0);
        assertThat(Word.getStyleFromWord("f\u0011oo", 1)).isEqualTo(0);
        assertThat(Word.getStyleFromWord("f\u0011oo", 2)).isEqualTo(Word.ITALIC);
        assertThat(Word.getStyleFromWord("😀" + BOLD, 3)).isEqualTo(Word.BOLD);
    }

    @Test
    public void insertionPreservesSurroundingStylesAndReportsInsertedRange()
    {
        Word.InsertResult result = Word.insertIntoWord("ab", "😀", 1, Word.BOLD);
        assertThat(result.word()).isEqualTo("a" + BOLD + "😀" + NORMAL + "b");
        assertThat(result.startOffset()).isEqualTo(1);
        assertThat(result.endOffset()).isEqualTo(4);
        assertThat(result
                .word()
                .substring(result.startOffset(),
                        result.endOffset()))
                .isEqualTo(BOLD + "😀");
    }

    @Test
    public void insertionHonoursExplicitStylesAndSupportsEmptyWordsAndEndOffsets()
    {
        assertThat(Word
                .insertIntoWord("", BOLD + "x" + NORMAL + "y", 0, Word.UNDERLINE)
                .word())
                .isEqualTo(BOLD + "x" + NORMAL + "y");
        assertThat(Word
                .insertIntoWord("😀", "x", 2, 0)
                .word()).isEqualTo("😀x");
        Word.InsertResult empty = Word.insertIntoWord("ab", "", 1, 0);
        assertThat(empty.word()).isEqualTo("ab");
        assertThat(empty.startOffset()).isEqualTo(1);
        assertThat(empty.endOffset()).isEqualTo(1);
    }

    @Test
    public void deletionUsesHalfOpenUtf16Ranges()
    {
        assertThat(Word.deleteFromWord("abcd", 1, 3)).isEqualTo("ad");
        assertThat(Word.deleteFromWord("abcd", 0, 2)).isEqualTo("cd");
        assertThat(Word.deleteFromWord("a😀b", 1, 3)).isEqualTo("ab");
        assertThat(Word.deleteFromWord("😀", 0, 2)).isEqualTo("");
        assertThat(Word.deleteFromWord("abc", 1, 1)).isEqualTo("abc");
    }

    @Test
    public void deletionRetainsRemainingStylesAndDropsUnusedChanges()
    {
        assertThat(Word.deleteFromWord(BOLD + "a" + NORMAL + "b", 1, 2)).isEqualTo("b");
        assertThat(Word.deleteFromWord(BOLD + "a" + NORMAL + "b", 2, 4)).isEqualTo(BOLD + "a");
        assertThat(Word.deleteFromWord("a" + BOLD + "😀" + NORMAL + "b", 2, 4)).isEqualTo("ab");
        assertThat(Word.deleteFromWord(BOLD + "😀" + NORMAL, 0, 4)).isEqualTo("");
    }

    @Test
    public void applyStyleTracksCursorAfterInsertedMarkers()
    {
        Word.StyleResult result = Word.applyStyleToWord("a😀b", Word.BOLD, Word.STYLE_ALL, 1, 3, 1);
        assertThat(result.word()).isEqualTo("a" + BOLD + "😀" + NORMAL + "b");
        assertThat(result.cursorOffset()).isEqualTo(2);
        assertThat(Word
                .applyStyleToWord("a😀b", Word.BOLD, Word.STYLE_ALL, 1, 3, 3)
                .cursorOffset()).isEqualTo(5);
    }

    @Test
    public void applyStyleCanRemoveOneFlagAndKeepOthers()
    {
        String both = Word.createStyleByte(Word.BOLD | Word.UNDERLINE);
        Word.StyleResult result = Word.applyStyleToWord(both + "ab", 0, ~Word.BOLD, 0, 3, 3);
        assertThat(result.word()).isEqualTo(UNDERLINE + "ab");
        assertThat(result.cursorOffset()).isEqualTo(3);
        assertThat(Word.applyStyleToWord("", Word.BOLD, -1, 0, 0, 0)).isEqualTo(new Word.StyleResult("", 0));
    }

    @Test
    public void editsNormalizeRedundantAndTrailingControls()
    {
        String messy = NORMAL + BOLD + BOLD + "😀" + NORMAL + BOLD;
        assertThat(Word.deleteFromWord(messy, 0, 0)).isEqualTo(BOLD + "😀");
        assertThat(Word
                .insertIntoWord(messy, "", 0, 0)
                .word()).isEqualTo(BOLD + "😀");
        assertThat(Word
                .applyStyleToWord(messy, 0, -1, 0, 0, 0)
                .word()).isEqualTo(BOLD + "😀");
    }

    @Test
    public void styleCharactersEncodeOnlyTheFourEmbeddedFlags()
    {
        for (int style = 0; style <= Word.STYLE_ALL; style++)
            assertThat(Word.createStyleByte(style)).isEqualTo(String.valueOf((char) (style | Word.STYLE_MARKER)));
        assertThat(Word.createStyleByte(Word.BRIGHT | Word.DIM)).isEqualTo(NORMAL);
    }

    @Test
    public void styledDrawingUsesCodePointsAndRendererWidths()
    {
        RecordingRenderer renderer = new RecordingRenderer();
        assertThat(Word.writeStyled(5, 2, "a😀b", 0, 1, 3, 0, renderer)).isEqualTo(0);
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
        assertThat(Word.writeStyled(3, 0, UNDERLINE + "x", Word.UNDERLINE, -1, -1, 0, renderer))
                .isEqualTo(Word.UNDERLINE);
        assertThat(renderer.glyphs)
                .containsExactly(new Glyph(2, 0, 160, Word.UNDERLINE), new Glyph(3, 0, 'x', Word.UNDERLINE));
        assertThat(Word.writeStyled(0, 0, "x", 0, 0, 1, 0, renderer)).isEqualTo(Word.REVERSE);
        assertThat(renderer.attributes).isEqualTo(0);
    }

    @Test
    public void offsetsCannotSplitSurrogatePairsOrLeaveTheString()
    {
        assertThatExceptionOfType(IllegalArgumentException.class).isThrownBy(() -> Word.nextCharInWord("😀", 1));
        assertThatExceptionOfType(IllegalArgumentException.class).isThrownBy(() -> Word.prevCharInWord("😀", 1));
        assertThatExceptionOfType(IllegalArgumentException.class).isThrownBy(() -> Word.insertIntoWord("😀", "x", 1, 0));
        assertThatExceptionOfType(IllegalArgumentException.class).isThrownBy(() -> Word.deleteFromWord("😀", 0, 1));
        assertThatExceptionOfType(IllegalArgumentException.class).isThrownBy(() -> Word.applyStyleToWord("😀",
                0,
                -1,
                0,
                2,
                1));
        assertThatExceptionOfType(IndexOutOfBoundsException.class).isThrownBy(() -> Word.getStyleFromWord("a", 2));
        assertThatExceptionOfType(IllegalArgumentException.class).isThrownBy(() -> Word.deleteFromWord("a", 1, 0));
    }

    /* The constructor must route default rendering to the supplied display only. */
    @Test
    public void styledDrawingUsesInjectedDisplay()
    {
        RecordingRenderer renderer = new RecordingRenderer();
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
            renderer.setAttributes(invocation.getArgument(1));
            return null;
        })
                .when(display)
                .dpy_setattr(anyInt(), anyInt());
        doAnswer(invocation -> {
            renderer.writeCodePoint(invocation.getArgument(0), invocation.getArgument(1),
                    invocation.getArgument(2));
            return null;
        })
                .when(display)
                .dpy_writechar(anyInt(), anyInt(), anyInt());
        doAnswer(invocation -> renderer.width(invocation.getArgument(0)))
                .when(display)
                .getCharacterWidth(anyInt());

        /* Draw the styled text and check the glyphs and final attributes. */
        Word word = new Word(display);
        assertThat(word.writeStyled(5, 2, BOLD + "😀a", 0, -1, -1, 0)).isEqualTo(Word.BOLD);
        assertThat(renderer.glyphs)
                .containsExactly(new Glyph(5, 2, 0x1f600, Word.BOLD), new Glyph(7, 2, 'a', Word.BOLD));
        assertThat(renderer.attributes).isEqualTo(0);
    }

    private record Glyph(int x, int y, int codePoint, int style)
    {
    }

    private static final class RecordingRenderer implements Word.Renderer
    {
        final List<Glyph> glyphs = new ArrayList<>();
        int attributes;

        @Override
        public void setAttributes(int attributes)
        {
            this.attributes = attributes;
        }

        @Override
        public void writeCodePoint(int x, int y, int codePoint)
        {
            glyphs.add(new Glyph(x, y, codePoint, attributes));
        }

        @Override
        public int width(int codePoint)
        {
            if (codePoint == 0x301)
                return 0;
            return codePoint == 0x1f600 ? 2 : 1;
        }
    }
}
