package com.cowlark.wordgrinder.document;

import com.cowlark.wordgrinder.eventbus.EventBus;
import com.cowlark.wordgrinder.nativeinterface.Display;
import com.cowlark.wordgrinder.nativeinterface.Screen;
import com.cowlark.wordgrinder.utils.Injector;
import com.google.common.collect.ImmutableList;
import org.jspecify.annotations.Nullable;
import org.junit.Test;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;

public final class ParagraphTest
{
    /* Supply deterministic terminal widths; wrapping must not invoke any drawing operations. */
    private static Screen screen()
    {
        Screen backend = mock(Screen.class, invocation -> {
            throw new AssertionError("Unexpected screen operation: " + invocation
                    .getMethod()
                    .getName());
        });
        doAnswer(invocation -> {
            String text = invocation.getArgument(0);
            int width = 0;
            for (int cp : text
                    .codePoints()
                    .toArray())
            {
                if (!Character.isISOControl(cp) && cp != 0x0301)
                    width += cp == '界' || cp == 0x1f600 ? 2 : 1;
            }
            return width;
        })
                .when(backend)
                .getStringWidth(anyString());
        return backend;
    }

    /* Pure paragraph operations must not attempt to draw through their injected renderer. */
    private static WordRenderer wordRenderer()
    {
        Display display = mock(Display.class, invocation -> {
            throw new AssertionError("Unexpected display operation: " + invocation
                    .getMethod()
                    .getName());
        });
        return new WordRenderer(display);
    }

    /* Bind deterministic collaborators for each independent paragraph builder. */
    private static Paragraph.Builder builder()
    {
        Injector.resetForTesting();
        Injector.bindInstance(Screen.class, screen());
        Injector.bindInstance(WordRenderer.class, wordRenderer());
        Injector.bindInstance(EventBus.class, new EventBus());
        return Paragraph.builder();
    }

    private static DocumentStyle style(int indent, @Nullable Integer firstIndent)
    {
        /* Only indentation fields matter for these paragraph queries. */
        return DocumentStyle
                .builder("Paragraph", "P")
                .setIndent(indent)
                .setFirstIndent(firstIndent)
                .build();
    }

    /* The paragraph view follows document edits and rejects direct mutation. */
    @Test
    public void exposesLiveReadOnlyParagraphs()
    {
        Paragraph.Builder builder = builder();
        Document document = new Document("test");
        List<Paragraph> view = document.getParagraphs();
        Paragraph paragraph = builder.setDocumentStyle("P").setWords("text").build();

        /* Replace the contents with a slice of the same view. */
        document.addParagraph(paragraph);
        document.setParagraphs(view.subList(1, 2));
        assertThat(view).containsExactly(paragraph);
        assertThatExceptionOfType(UnsupportedOperationException.class).isThrownBy(view::clear);
    }

    /* Unnumbered list paragraphs continue numbering, while normal text resets it. */
    @Test
    public void renumbersDocumentListsAndCountsWords()
    {
        Paragraph.Builder builder = builder();
        Document document = new Document("test");
        DocumentStyle numbered = DocumentStyle
                .builder("Numbered", "N")
                .setList(true)
                .setNumbered(true)
                .build();
        DocumentStyle bulleted = DocumentStyle
                .builder("Bulleted", "B")
                .setList(true)
                .setBullet("*")
                .build();
        Paragraph first = builder
                .setDocumentStyle(numbered.name())
                .setWords("one", "two")
                .build();
        Paragraph bullet = builder
                .setDocumentStyle(bulleted.name())
                .setWords("three")
                .build();
        Paragraph second = builder
                .setDocumentStyle(numbered.name())
                .setWords("four")
                .build();
        Paragraph plain = builder
                .setDocumentStyle("P")
                .setWords("five")
                .build();
        Paragraph restarted = builder
                .setDocumentStyle(numbered.name())
                .setWords("six")
                .build();
        document.setParagraphs(List.of(first, bullet, second, plain, restarted));

        /* Verify the visible list numbers and the total across all paragraphs. */
        document.renumber(Map.of(numbered.name(), numbered, bulleted.name(), bulleted));
        assertThat(first.getNumber()).isEqualTo(1);
        assertThat(bullet.getNumber()).isEqualTo(0);
        assertThat(second.getNumber()).isEqualTo(2);
        assertThat(plain.getNumber()).isEqualTo(0);
        assertThat(restarted.getNumber()).isEqualTo(1);
        assertThat(document.getWordCount()).isEqualTo(6);
    }

    @Test
    public void buildersSnapshotWordsAndPreserveIterationOrder()
    {
        /* Copy the input while retaining the supplied style. */
        ImmutableList<String> input = ImmutableList.of("one", "two");
        Paragraph paragraph = builder()
                .setDocumentStyle("P")
                .setWords(input)
                .build();
        assertThat(paragraph.getStyle()).isEqualTo("P");
        assertThat(paragraph.getWords()).containsExactly("one", "two");

        /* Iteration yields the immutable snapshot in order. */
        List<String> iterated = new ArrayList<>();
        for (String word : paragraph)
            iterated.add(word);
        assertThat(iterated).containsExactly("one", "two");
        assertThat(builder()
                .setDocumentStyle("P")
                .setWords("one", "two")
                .build()
                .getWords())
                .isEqualTo(paragraph.getWords());
    }

    @Test
    public void reusedBuildersKeepPreviouslyBuiltParagraphsImmutable()
    {
        /* Snapshot mutable input when setting words, including before the first build. */
        String originalStyle = "P";
        List<String> input = new ArrayList<>(List.of("original"));
        Paragraph.Builder builder = builder()
                .setDocumentStyle(originalStyle)
                .setWords(input);
        input.set(0, "changed");
        Paragraph original = builder.build();
        assertThat(original.getWords()).containsExactly("original");

        /* Reconfiguring the builder must not alter a paragraph or its cached layout. */
        Paragraph.WrapData layout = original.wrap(20, false);
        String replacementStyle = "H1";
        Paragraph replacement =
                builder
                        .setDocumentStyle(replacementStyle)
                        .setWords("replacement")
                        .build();
        assertThat(original.getStyle()).isEqualTo(originalStyle);
        assertThat(replacement.getStyle()).isEqualTo(replacementStyle);
        assertThat(original.getWords()).containsExactly("original");
        assertThat(replacement.getWords()).containsExactly("replacement");
        assertThat(original.wrap(20, false)).isSameAs(layout);
    }

    @Test
    public void builderRequiresAStyleAndDefaultsToEmptyWords()
    {
        /* Omitted required configuration fails before constructing an incomplete paragraph. */
        Paragraph.Builder builder = builder();
        assertThatExceptionOfType(IllegalStateException.class).isThrownBy(builder::build);
        assertThat(builder
                .setDocumentStyle("P")
                .build()
                .getWords()).isEmpty();
    }

    @Test
    public void setTextMatchesLuaWhitespaceAndPreservesStyledWords()
    {
        /* Only the four Lua separators split words; Unicode and embedded styles survive. */
        Paragraph paragraph = builder()
                .setDocumentStyle("P")
                .setText(" \t\u0018Héllo\n😀\r\nworld\u00a0joined\tform\ffeed  ")
                .build();
        assertThat(paragraph.getWords()).containsExactly("\u0018Héllo", "😀", "world\u00a0joined", "form\ffeed");
    }

    @Test
    public void setTextReplacesWordsWithoutChangingPreviouslyBuiltParagraphs()
    {
        /* Text and word setters replace the same snapshot, with the last setter taking effect. */
        Paragraph.Builder builder = builder()
                .setDocumentStyle("P")
                .setWords("original");
        Paragraph original = builder.build();
        assertThat(builder
                .setText("one two")
                .build()
                .getWords()).containsExactly("one", "two");
        assertThat(builder
                .setWords("explicit")
                .build()
                .getWords()).containsExactly("explicit");
        assertThat(original.getWords()).containsExactly("original");

        /* Unlike an omitted word list, empty text deliberately contains one empty word. */
        assertThat(builder
                .setText("")
                .build()
                .getWords()).containsExactly("");
        assertThat(builder
                .setText(" \t\r\n")
                .build()
                .getWords()).containsExactly("");
    }

    @Test
    public void copyingPreservesWordsAndStyleButNotParagraphNumber()
    {
        /* Copying retains the immutable content and style. */
        Paragraph original = builder()
                .setDocumentStyle("P")
                .setWords("first", "second")
                .build();
        Paragraph copy = original.copy();
        assertThat(copy.getStyle()).isEqualTo(original.getStyle());
        assertThat(copy.getWords()).isEqualTo(original.getWords());
        assertThat(copy.getNumber()).isEqualTo(0);

        /* Both instances reject edits through the List interface. */
        List<String> copiedWords = copy.getWords();
        List<String> originalWords = original.getWords();
        assertThatExceptionOfType(UnsupportedOperationException.class)
                .isThrownBy(() -> copiedWords.set(0, "changed"));
        assertThatExceptionOfType(UnsupportedOperationException.class)
                .isThrownBy(() -> originalWords.add("changed"));
        assertThat(original
                .getWords()
                .get(0)).isEqualTo("first");
        assertThat(original.getStyle()).isEqualTo("P");
    }

    @Test
    public void arraysAndIteratorsCannotMutateParagraphWords()
    {
        /* Mutating the varargs array must not change the snapshot. */
        String[] input = {"first", "second"};
        Paragraph paragraph = builder()
                .setDocumentStyle("P")
                .setWords(input)
                .build();
        input[0] = "changed";
        assertThat(paragraph.getWords()).containsExactly("first", "second");

        /* Public list access, sublists, and iteration must all reject mutation. */
        List<String> words = paragraph.getWords();
        assertThatExceptionOfType(UnsupportedOperationException.class).isThrownBy(words::clear);
        assertThatExceptionOfType(UnsupportedOperationException.class)
                .isThrownBy(() -> words
                        .subList(0, 1)
                        .clear());
        Iterator<String> iterator = paragraph.iterator();
        iterator.next();
        assertThatExceptionOfType(UnsupportedOperationException.class).isThrownBy(iterator::remove);
    }

    @Test
    public void invalidSlicesAndLineIndicesAreRejected()
    {
        /* Fail on invalid indices rather than silently truncating at the start. */
        Paragraph paragraph = builder()
                .setDocumentStyle("P")
                .setWords("word")
                .build();
        assertThatExceptionOfType(IndexOutOfBoundsException.class).isThrownBy(() -> paragraph.sub(-1));
        assertThatExceptionOfType(IndexOutOfBoundsException.class).isThrownBy(() -> paragraph.sub(2));
        assertThatExceptionOfType(IndexOutOfBoundsException.class).isThrownBy(() -> paragraph.sub(0, -1));
        assertThatExceptionOfType(IndexOutOfBoundsException.class).isThrownBy(() -> paragraph
                .wrap(80, false)
                .getIndentOfLine(-1));
    }

    @Test
    public void textStripsEmbeddedStylesAndPreservesUnicode()
    {
        /* Joining words preserves Unicode and removes only the word control codes. */
        Paragraph paragraph = builder()
                .setDocumentStyle("P")
                .setWords("\u0018Héllo", "😀\u0010world")
                .build();
        assertThat(paragraph.toString()).isEqualTo("Héllo 😀world");
        assertThat(builder()
                .setDocumentStyle("P")
                .build()
                .toString())
                .isEqualTo("");
    }

    @Test
    public void indentationUsesFirstLineOverrideThenOrdinaryIndentThenZero()
    {
        /* Resolve indentation from the current style definition for the same paragraph. */
        Document document = new Document("test");
        Paragraph.WrapData zeroOverride = document.wrapParagraph(0, Map.of("P", style(4, 0)));
        assertThat(zeroOverride.getIndentOfLine(0)).isZero();
        assertThat(zeroOverride.getIndentOfLine(1)).isEqualTo(4);

        /* Missing indentation values fall back in the same order as Lua. */
        assertThat(document
                .wrapParagraph(0, Map.of("P", style(4, 7)))
                .getIndentOfLine(0)).isEqualTo(7);
        assertThat(document
                .wrapParagraph(0, Map.of("P", style(4, null)))
                .getIndentOfLine(0)).isEqualTo(4);
        assertThat(document
                .wrapParagraph(0, Map.of("P", style(0, null)))
                .getIndentOfLine(0)).isZero();
        assertThat(document
                .wrapParagraph(0, Map.of("P", style(0, 7)))
                .getIndentOfLine(2)).isZero();
    }

    /* Preserve all three wrapping fixtures from tests/line-wrapping.lua with zero-based indices. */
    @Test
    public void wrapsLikeTheLuaRegressionFixtures()
    {
        String[] words = "The quick brown fox jumps over the lazy dog.".split(" ");
        Paragraph.WrapData ordinary = builder()
                .setDocumentStyle("P")
                .setWords(words)
                .build()
                .wrap(20, false);
        assertThat(ordinary
                .lines()
                .stream()
                .map(Paragraph.Line::words)
                .toList())
                .isEqualTo(List.of(List.of(0, 1, 2), List.of(3, 4, 5, 6), List.of(7, 8)));
        assertThat(ordinary.xs()).containsExactly(0, 4, 10, 0, 4, 10, 15, 0, 5);
        assertThat(ordinary
                .lines()
                .stream()
                .map(Paragraph.Line::firstWord)
                .toList()).containsExactly(0, 3, 7);

        /* Ordinary indentation affects every line, while the first-line override affects only
        one. */
        Paragraph.WrapData indented = builder()
                .setDocumentStyle("P")
                .setWords(words)
                .build()
                .wrap(20, false, 4, 4);
        assertThat(indented
                .lines()
                .stream()
                .map(Paragraph.Line::words)
                .toList())
                .isEqualTo(List.of(List.of(0, 1), List.of(2, 3), List.of(4, 5, 6), List.of(7, 8)));
        assertThat(indented.xs()).containsExactly(0, 4, 0, 6, 0, 6, 11, 0, 5);
        Paragraph.WrapData firstIndent = builder()
                .setDocumentStyle("P")
                .setWords(words)
                .build()
                .wrap(20, false, 15, 0);
        assertThat(firstIndent
                .lines()
                .stream()
                .map(Paragraph.Line::words)
                .toList())
                .isEqualTo(List.of(List.of(0), List.of(1, 2, 3), List.of(4, 5, 6), List.of(7, 8)));
        assertThat(firstIndent.xs()).containsExactly(0, 0, 6, 12, 0, 6, 11, 0, 5);
    }

    /* Sentence spacing participates in the cache and can change both positions and line breaks. */
    @Test
    public void cachesBothWidthAndFullStopSpacing()
    {
        Paragraph paragraph = builder()
                .setDocumentStyle("P")
                .setWords("Hi.", "there", "friend")
                .build();
        Paragraph.WrapData single = paragraph.wrap(11, false);
        assertThat(paragraph.wrap(11, false)).isSameAs(single);
        assertThat(single.xs()).containsExactly(0, 4, 0);
        Paragraph.WrapData doubled = paragraph.wrap(11, true);
        assertThat(doubled).isNotSameAs(single);
        assertThat(paragraph.wrap(11, true)).isSameAs(doubled);
        assertThat(doubled
                .lines()
                .stream()
                .map(Paragraph.Line::words)
                .toList())
                .isEqualTo(List.of(List.of(0), List.of(1), List.of(2)));
        assertThat(doubled.wrapWidth()).isEqualTo(11);
        assertThat(doubled.fullStopSpaces()).isTrue();
        assertThat(doubled.xs()).containsExactly(0, 0, 0);
        Paragraph.WrapData wider = paragraph.wrap(30, true);
        assertThat(wider).isNotSameAs(doubled);
        assertThat(wider.xs()).containsExactly(0, 5, 11);
        assertThat(paragraph.wrap(11, false)).isEqualTo(single);
    }

    /* The Lua algorithm tests a word together with its trailing spacing, using >=. */
    @Test
    public void preservesExactFitAndOversizedFirstWordBehaviour()
    {
        Paragraph paragraph = builder()
                .setDocumentStyle("P")
                .setWords("abc")
                .build();
        Paragraph.WrapData exact = paragraph.wrap(4, false);
        assertThat(exact
                .lines()
                .stream()
                .map(Paragraph.Line::words)
                .toList())
                .isEqualTo(List.of(List.of(), List.of(0)));
        assertThat(exact
                .lines()
                .stream()
                .map(Paragraph.Line::firstWord)
                .toList()).containsExactly(0, 0);
        assertThat(paragraph
                .wrap(2, false)
                .lines()).isEqualTo(exact.lines());
        assertThat(paragraph
                .wrap(0, false)
                .lines()).isEqualTo(exact.lines());
        assertThat(paragraph
                .wrap(5, false)
                .lines()
                .stream()
                .map(Paragraph.Line::words)
                .toList())
                .isEqualTo(List.of(List.of(0)));
    }

    /* Screen metrics account for wide glyphs, combining marks and embedded style controls. */
    @Test
    public void wrapsUsingTerminalCellWidths()
    {
        Paragraph paragraph = builder()
                .setDocumentStyle("P")
                .setWords("\u0018界", "e\u0301", "😀")
                .build();
        Paragraph.WrapData wrapped = paragraph.wrap(6, false);
        assertThat(wrapped
                .lines()
                .stream()
                .map(Paragraph.Line::words)
                .toList())
                .isEqualTo(List.of(List.of(0, 1), List.of(2)));
        assertThat(wrapped.xs()).containsExactly(0, 3, 0);
    }

    /* Sentence markers use raw word endings, and always include the final word. */
    @Test
    public void retainsLuaSentenceMarkersAndRawFullStopDetection()
    {
        Paragraph paragraph = builder()
                .setDocumentStyle("P")
                .setWords("Hello", "world", "Stop.", "Next", "é", "tail", "")
                .build();
        assertThat(paragraph
                .wrap(80, false)
                .sentences()).isEqualTo(Set.of(0, 3, 5, 6));
        Paragraph styled = builder()
                .setDocumentStyle("P")
                .setWords("One.\u0010", "two", "three")
                .build();
        assertThat(styled
                .wrap(80, true)
                .sentences()).isEqualTo(Set.of(0, 1, 2));
        assertThat(styled
                .wrap(80, true)
                .xs()).containsExactly(0, 5, 9);
    }

    /* Empty content and an explicit empty word remain distinct, and layouts stay immutable. */
    @Test
    public void handlesEmptyParagraphsAndKeepsLayoutsImmutable()
    {
        Paragraph.WrapData empty = builder()
                .setDocumentStyle("P")
                .build()
                .wrap(20, false);
        assertThat(empty.lines()).isEmpty();
        assertThat(empty.xs()).isEmpty();
        assertThat(empty.sentences()).isEqualTo(Set.of());
        Paragraph paragraph = builder()
                .setDocumentStyle("P")
                .setWords("")
                .build();
        Paragraph.WrapData oneWord = paragraph.wrap(20, false);
        assertThat(oneWord
                .lines()
                .stream()
                .map(Paragraph.Line::words)
                .toList()).isEqualTo(List.of(List.of(0)));
        assertThat(oneWord.sentences()).isEqualTo(Set.of(0));
        /* Attempt mutation through the collection interfaces exposed by the layout. */
        List<Paragraph.Line> lines = oneWord.lines();
        List<Integer> words = lines
                .getFirst()
                .words();
        Set<Integer> sentences = oneWord.sentences();
        List<Integer> xs = oneWord.xs();
        assertThatExceptionOfType(UnsupportedOperationException.class).isThrownBy(lines::clear);
        assertThatExceptionOfType(UnsupportedOperationException.class).isThrownBy(() -> words.add(1));
        assertThatExceptionOfType(UnsupportedOperationException.class).isThrownBy(() -> sentences.add(1));
        assertThatExceptionOfType(UnsupportedOperationException.class).isThrownBy(() -> xs.set(0, 9));
        assertThat(paragraph
                .copy()
                .wrap(20, false)).isEqualTo(oneWord);
    }

}
