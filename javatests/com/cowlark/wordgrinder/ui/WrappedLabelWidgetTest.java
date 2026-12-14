package com.cowlark.wordgrinder.ui;

import com.cowlark.wordgrinder.document.Word;
import com.cowlark.wordgrinder.document.WordRenderer;
import com.cowlark.wordgrinder.eventbus.DrawWordEvent;
import com.cowlark.wordgrinder.eventbus.EventBus;
import com.cowlark.wordgrinder.nativeinterface.Display;
import com.cowlark.wordgrinder.nativeinterface.Screen;
import com.cowlark.wordgrinder.nativeinterface.Screen.KeyInputEvent;
import com.cowlark.wordgrinder.utils.Injector;
import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;
import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.fail;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.spy;

/**
 * Exercises paragraph-based labels, including their integration with stretchy forms.
 */
public class WrappedLabelWidgetTest
{
    @Rule public final TemporaryFolder files = new TemporaryFolder();

    /* The file browser completes relative to the directory it is displaying. */
    @Test
    public void browsesDirectoriesAndCompletesRelativeFilenames() throws IOException
    {
        Drawing drawing = new Drawing();
        Ui ui = new Ui(drawing.screen);
        FileBrowser browser = new FileBrowser(ui, new Browser(ui));
        File directory = files.newFolder("documents");
        File document = new File(directory, "draft.wg");
        assertThat(document.createNewFile()).isTrue();
        assertThat(new File(directory, ".hidden").createNewFile()).isTrue();
        for (String key : List.of("KEY_RETURN", "d", "KEY_TAB", "KEY_RETURN"))
            drawing.screen.events.add(new KeyInputEvent(key));

        assertThat(browser.run("Open", "File:", false,
                directory.getAbsolutePath(), null))
                .isEqualTo(document.getCanonicalPath());
        assertThat(drawing.screen.writes).noneMatch(write -> write.endsWith(".hidden"));
    }

    /* An affirmative answer permits overwrite, and Escape cancels the whole save. */
    @Test
    public void asksBeforeOverwritingAnExistingFile() throws IOException
    {
        Drawing drawing = new Drawing();
        Ui ui = new Ui(drawing.screen);
        FileBrowser browser = new FileBrowser(ui, new Browser(ui));
        String document = files
                .newFile("existing.wg")
                .getCanonicalPath();

        drawing.screen.events.add(new KeyInputEvent("KEY_RETURN"));
        drawing.screen.events.add(new KeyInputEvent("y"));
        assertThat(browser.run("Save", "File:", true, document, null)).isEqualTo(document);

        drawing.screen.events.add(new KeyInputEvent("KEY_RETURN"));
        drawing.screen.events.add(new KeyInputEvent("KEY_ESCAPE"));
        assertThat(browser.run("Save", "File:", true, document, null)).isNull();
    }

    /* Split the same four whitespace characters as Lua and draw at the assigned origin. */
    @Test
    public void wrapsWhitespaceAndRendersEachLineWithoutEvents()
    {
        Drawing drawing = new Drawing();
        WrappedLabelWidget label =
                drawing.label(" \tThe quick\nbrown\rfox jumps over the lazy dog.  ", 20);
        label.setRealx1(5);
        label.setRealy1(7);
        assertThat(label.isFocusable()).isFalse();
        assertThat(label.calculateHeight()).isEqualTo(3);
        assertThat(drawing.glyphs).isEmpty();
        label.draw();
        assertThat(drawing.row(7, 5)).isEqualTo("The quick brown");
        assertThat(drawing.row(8, 5)).isEqualTo("fox jumps over the");
        assertThat(drawing.row(9, 5)).isEqualTo("lazy dog.");
        assertThat(drawing.attributes).isEqualTo(0);
    }

    /* Empty or whitespace-only labels are represented by one empty paragraph word. */
    @Test
    public void emptyLabelsOccupyOneLine()
    {
        Drawing drawing = new Drawing();
        for (String text : List.of("", " \t\r\n"))
        {
            WrappedLabelWidget label = drawing.label(text, 20);
            assertThat(label.calculateHeight()).isEqualTo(1);
            label.draw();
        }
        assertThat(drawing.glyphs).isEmpty();
    }

    /* Width and sentence-spacing changes must affect both measured and rendered layout. */
    @Test
    public void reflowsAfterWidthTextAndSpacingChanges()
    {
        Drawing drawing = new Drawing();
        WrappedLabelWidget label = drawing.label("Hi. there friend", 11);
        assertThat(label.calculateHeight()).isEqualTo(2);
        label.setFullStopSpaces(true);
        assertThat(label.calculateHeight()).isEqualTo(3);
        label.draw();
        assertThat(drawing.row(0, 0)).isEqualTo("Hi.");
        assertThat(drawing.row(1, 0)).isEqualTo("there");
        assertThat(drawing.row(2, 0)).isEqualTo("friend");
        label.setRealwidth(30);
        assertThat(label.calculateHeight()).isEqualTo(1);
        label.setValue("replacement");
        drawing.glyphs.clear();
        label.draw();
        assertThat(drawing.row(0, 0)).isEqualTo("replacement");
    }

    /* Paragraph rendering retains embedded styles and measures wide characters in cells. */
    @Test
    public void preservesStylesAndUnicodeCellWidths()
    {
        Drawing drawing = new Drawing();
        WrappedLabelWidget label = drawing.label(Word.createStyleByte(Word.BOLD) + "界 a 😀", 6);
        assertThat(label.calculateHeight()).isEqualTo(2);
        label.draw();
        assertThat(drawing.glyphs)
                .containsExactly(
                        new Glyph(0, 0, '界', Word.BOLD),
                        new Glyph(3, 0, 'a', 0),
                        new Glyph(0, 1, 0x1f600, 0));
    }

    /* Stretchy forms obtain their height from the same wrapping used for drawing. */
    @Test
    public void sizesStretchyFormsFromWrappedLabelHeight()
    {
        Drawing drawing = new Drawing();
        WrappedLabelWidget label = new WrappedLabelWidget()
                .setBounds(1, 1, -1, -1)
                .setValue("The quick brown fox jumps over the lazy dog.");
        drawing.screen.events.add(new KeyInputEvent("KEY_ESCAPE"));
        assertThat(new Ui(drawing.screen)
                .newForm()
                .setSize(22, 2)
                .setStretchy(true)
                .add(label)
                .run())
                .isFalse();
        assertThat(label.getRealwidth()).isEqualTo(20);
        assertThat(label.getRealheight()).isEqualTo(3);
        assertThat(drawing.row(10, 30)).isEqualTo("The quick brown");
        assertThat(drawing.row(11, 30)).isEqualTo("fox jumps over the");
        assertThat(drawing.row(12, 30)).isEqualTo("lazy dog.");
    }

    /* Record styled glyphs separately from the screen's form-frame writes. */
    private record Glyph(int x, int y, int codePoint, int attributes)
    {
    }

    private static class Drawing
    {
        final TestScreen screen = spy(new TestScreen()
        {
            @Override
            public int getStringWidth(String text)
            {
                return super.getStringWidth(Word.getWordText(text));
            }
        });
        final EventBus events = new EventBus();
        final List<Glyph> glyphs = new ArrayList<>();
        final Display display = createDisplay();
        int attributes;

        /* No label operation may notify spellcheckers or any other word listeners. */
        Drawing()
        {
            Injector.bindInstance(Screen.class, screen);
            Injector.bindInstance(WordRenderer.class, new WordRenderer(display));
            Injector.bindInstance(EventBus.class, events);
            events.addEventListener(DrawWordEvent.class, event -> fail("Labels must suppress DrawWord"));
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
            doAnswer(invocation -> screen.getStringWidth(Character.toString(invocation.<Integer>getArgument(0))))
                    .when(backend)
                    .getCharacterWidth(anyInt());
            return backend;
        }

        /* Attach the screen as Form.add normally does, without needing to run an input loop. */
        WrappedLabelWidget label(String text, int width)
        {
            WrappedLabelWidget label = new WrappedLabelWidget().setValue(text);
            new Ui(screen)
                    .newForm()
                    .add(label);
            label.setRealwidth(width);
            return label;
        }

        /* Recover visible text from glyph coordinates, including the unpainted spaces. */
        String row(int y, int x)
        {
            StringBuilder text = new StringBuilder();
            int column = x;
            for (Glyph glyph : glyphs)
            {
                if (glyph.y() == y)
                {
                    while (column < glyph.x())
                    {
                        text.append(' ');
                        column++;
                    }
                    text.appendCodePoint(glyph.codePoint());
                    column = glyph.x() +
                            screen.getStringWidth(new String(Character.toChars(glyph.codePoint())));
                }
            }
            return text.toString();
        }
    }
}
