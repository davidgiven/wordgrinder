package com.cowlark.wordgrinder.app;

import com.cowlark.wordgrinder.document.GlobalSettings;
import com.cowlark.wordgrinder.document.Paragraph;
import com.cowlark.wordgrinder.document.Word;
import com.cowlark.wordgrinder.eventbus.EventBus;
import com.cowlark.wordgrinder.eventbus.RedrawEvent;
import com.cowlark.wordgrinder.nativeinterface.Clipboard;
import com.cowlark.wordgrinder.nativeinterface.Display;
import com.cowlark.wordgrinder.nativeinterface.Screen;
import com.cowlark.wordgrinder.nativeinterface.Screen.InputEvent;
import com.cowlark.wordgrinder.nativeinterface.Screen.KeyInputEvent;
import com.cowlark.wordgrinder.nativeinterface.System;
import com.cowlark.wordgrinder.ui.Ui;
import com.cowlark.wordgrinder.utils.Injector;
import org.junit.Rule;
import org.junit.rules.TemporaryFolder;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Queue;

import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;

abstract class WordProcessorTestSupport
{
    @Rule public final TemporaryFolder files = new TemporaryFolder();

    /* An Error terminates the intentionally endless loop without entering its recovery handler. */
    static final class Stop extends Error
    {
    }

    static class RecordingProcessor extends WordProcessorImpl
    {
        /* Record recovery dialogues and share the production redraw event path. */
        final List<String> dialogues = new ArrayList<>();
        private final EventBus bus;

        /* Register the recording subclass under the type used by injected actions. */
        RecordingProcessor(Ui ui, Screen screen, EventBus bus, GlobalSettings settings, System system)
        {
            /* NavigationActions is unused by the input-loop scenarios in this fixture. */
            super(ui, screen, bus, null, settings, system);
            this.bus = bus;

            /* Let actions resolve this fixture's editor. */
            Injector.bindInstance(WordProcessor.class, this);
        }

        @Override
        public void modalMessage(String title, String text)
        {
            dialogues.add(title + "\n" + text);
            bus.fireEvent(RedrawEvent.INSTANCE);
        }
    }

    /* Retain cell coordinates so tests can distinguish the message and status rows. */
    record ScreenWrite(int x, int y, String text)
    {
    }

    /* Script input independently of cursor blink periods; idle listeners end simulated timeouts. */
    class Fixture
    {
        final Queue<InputEvent> input = new ArrayDeque<>();
        final List<ScreenWrite> writes = new ArrayList<>();
        final List<ScreenWrite> reversedGlyphs = new ArrayList<>();
        final EventBus bus = new EventBus();
        final Screen screen = createScreen();
        final Ui ui = new Ui(screen);
        final Display display = createDisplay();
        final List<Integer> exitStatuses = new ArrayList<>();
        final GlobalSettings settings = new GlobalSettings();
        final Clipboard clipboard = mock(Clipboard.class);
        final RecordingProcessor processor = createProcessor();
        ScreenWrite cursor;
        int attributes;
        int redraws;
        boolean idling;
        boolean unicode;
        Clipboard.Contents clipboardContents = new Clipboard.Contents(null, null);

        /* Provide screen metrics and capture the editor's visible output. */
        private Screen createScreen()
        {
            Screen backend = mock(Screen.class, invocation -> {
                if (invocation
                        .getMethod()
                        .getReturnType() != void.class)
                    throw new AssertionError("Unexpected screen call: " + invocation
                            .getMethod()
                            .getName());
                return null;
            });
            doReturn(new int[]{80, 24})
                    .when(backend)
                    .getScreenSize();
            doAnswer(invocation -> unicode)
                    .when(backend)
                    .useUnicode();
            doAnswer(invocation -> invocation
                    .<String>getArgument(0)
                    .length())
                    .when(backend)
                    .getStringWidth(anyString());
            doAnswer(invocation -> {
                String value = invocation.getArgument(0);
                int width = invocation.getArgument(1);
                return value.substring(0, Math.min(value.length(), width));
            })
                    .when(backend)
                    .getBoundedString(anyString(), anyInt());

            /* Keep track of text, cursor movement and completed screen clears. */
            doAnswer(invocation -> {
                cursor = new ScreenWrite(invocation.getArgument(0), invocation.getArgument(1), "");
                return null;
            })
                    .when(backend)
                    .gotoXY(anyInt(), anyInt());
            doAnswer(invocation -> {
                writes.add(new ScreenWrite(invocation.getArgument(0), invocation.getArgument(1),
                        invocation.getArgument(2)));
                return null;
            })
                    .when(backend)
                    .write(anyInt(), anyInt(), anyString());
            doAnswer(invocation -> {
                redraws++;
                return null;
            })
                    .when(backend)
                    .clearScreen();

            /* Deliver queued input or simulate an idle timeout. */
            doAnswer(invocation -> nextEvent())
                    .when(backend)
                    .getEvent();
            doAnswer(invocation -> nextEvent())
                    .when(backend)
                    .getEvent(anyDouble());
            return backend;
        }

        /* Stop the editor loop once the fixture has consumed all its input. */
        private InputEvent nextEvent()
        {
            if (idling)
                return new KeyInputEvent("KEY_TIMEOUT");
            if (input.isEmpty())
                throw new Stop();
            return input.remove();
        }

        /* Capture glyphs drawn under the reverse-video attribute. */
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
                if ((attributes & Word.REVERSE) != 0)
                    reversedGlyphs.add(new ScreenWrite(invocation.getArgument(0), invocation.getArgument(1),
                            Character.toString(invocation.<Integer>getArgument(2))));
                return null;
            })
                    .when(backend)
                    .dpy_writechar(anyInt(), anyInt(), anyInt());
            doReturn(1)
                    .when(backend)
                    .getCharacterWidth(anyInt());
            return backend;
        }

        /* Register the screen and renderer before the editor builds its initial paragraph. */
        private RecordingProcessor createProcessor()
        {
            Injector.resetForTesting();
            /* Simulate both clipboard formats with the same backend. */
            doAnswer(invocation -> clipboardContents)
                    .when(clipboard)
                    .clipboardGet();
            doAnswer(invocation -> {
                clipboardContents = new Clipboard.Contents(invocation.getArgument(0), invocation.getArgument(1));
                return null;
            })
                    .when(clipboard)
                    .clipboardSet(any(), any());
            Injector.bindInstance(Clipboard.class, clipboard);

            Injector.bindInstance(Screen.class, screen);
            Injector.bindInstance(Ui.class, ui);
            Injector.bindInstance(Word.class, new Word(display));
            Injector.bindInstance(EventBus.class, bus);
            settings.lookandfeel.terminators = false;
            Injector.bindInstance(GlobalSettings.class, settings);

            /* Record exit requests without terminating the test process. */
            System system = mock(System.class, invocation -> {
                throw new AssertionError("Unexpected system call: " + invocation
                        .getMethod()
                        .getName());
            });
            doAnswer(invocation -> {
                exitStatuses.add(invocation.getArgument(0));
                return null;
            })
                    .when(system)
                    .exit(anyInt());
            doReturn(files
                    .getRoot()
                    .toPath()
                    .resolve("config")
                    .toString())
                    .when(system)
                    .getConfigDirectory();
            Injector.bindInstance(System.class, system);
            return new RecordingProcessor(ui, screen, bus, settings, system);
        }

        /* Message-only assertions exclude the visible status bar's bottom row. */
        List<String> messageWrites()
        {
            return writes
                    .stream()
                    .filter(write -> write.y() < 23)
                    .map(ScreenWrite::text)
                    .toList();
        }

        /* Build model paragraphs with the same rendering environment as the editor. */
        Paragraph paragraph(String... words)
        {
            return Paragraph
                    .builder()
                    .setDocumentStyle("P")
                    .setWords(words)
                    .build();
        }

        void keys(String... keys)
        {
            for (String key : keys)
                input.add(new KeyInputEvent(key));
        }

        void run()
        {
            assertThatExceptionOfType(Stop.class).isThrownBy(processor::run);
        }
    }
}
