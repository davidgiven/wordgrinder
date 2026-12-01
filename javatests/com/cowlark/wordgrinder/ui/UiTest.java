package com.cowlark.wordgrinder.ui;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.mockito.Mockito.doReturn;

import com.cowlark.wordgrinder.nativeinterface.Colour;
import com.cowlark.wordgrinder.nativeinterface.Screen.KeyInputEvent;
import com.cowlark.wordgrinder.nativeinterface.Screen.MouseInputEvent;
import org.junit.Test;
import java.util.List;

/**
 * Exercises drawing and timed input through an injected screen.
 */
public class UiTest
{
    /* Explicit theme selection keeps colour expectations independent of the UI default. */
    @Test
    public void resolvesColoursFromSelectedPalette()
    {
        TestScreen screen = TestScreen.create();
        Ui ui = new Ui(screen);
        ui.setTheme("Light");
        ui.setColour("ControlFG", "ControlBG");
        assertThat(screen.foreground).isEqualTo(new Colour(0.2f, 0.2f, 0.2f));
        assertThat(screen.background).isEqualTo(new Colour(0.85f, 0.85f, 0.85f));
        ui.setTheme("Dark");
        ui.setColour("ControlFG", "ControlBG");
        assertThat(screen.foreground).isEqualTo(new Colour(1, 1, 0));
        assertThat(screen.background).isEqualTo(new Colour(0.14f, 0.22f, 0.4f));
    }

    /* Missing colours preserve the Lua white foreground and black background defaults. */
    @Test
    public void suppliesMissingColourDefaults()
    {
        TestScreen screen = TestScreen.create();
        Ui ui = new Ui(screen);
        ui.setTheme("Light");
        ui.setColour(null, "missing");
        assertThat(screen.foreground).isEqualTo(new Colour(1, 1, 1));
        assertThat(screen.background).isEqualTo(new Colour(0, 0, 0));
    }

    /* Timeouts alternate cursor phases and truncate the final wait. */
    @Test
    public void blinkingHonoursTimeout()
    {
        TestScreen screen = TestScreen.create();
        for (int i = 0; i < 3; i++)
            screen.events.add(new KeyInputEvent("KEY_TIMEOUT"));
        assertThat(new Ui(screen).getCharWithBlinkingCursor(1.5)).isEqualTo(new KeyInputEvent("KEY_TIMEOUT"));
        assertThat(screen.periods).hasSize(3);
        assertThat(screen.periods.get(0)).isCloseTo(0.8, within(0.000001));
        assertThat(screen.periods.get(1)).isCloseTo(0.53, within(0.000001));
        assertThat(screen.periods.get(2)).isCloseTo(0.17, within(0.000001));
        assertThat(screen.visibility).containsExactly(true, false, true, false);
    }

    /* Input received while hidden is returned unchanged and restores the cursor. */
    @Test
    public void blinkingReturnsInput()
    {
        TestScreen screen = TestScreen.create();
        MouseInputEvent event = new MouseInputEvent(4, 5, true, true);
        screen.events.add(new KeyInputEvent("KEY_TIMEOUT"));
        screen.events.add(event);
        assertThat(new Ui(screen).getCharWithBlinkingCursor()).isSameAs(event);
        assertThat(screen.visibility).containsExactly(true, false, true);
    }

    /* Expired waits show the cursor without polling for input. */
    @Test
    public void expiredWaitDoesNotRead()
    {
        TestScreen screen = TestScreen.create();
        assertThat(new Ui(screen).getCharWithBlinkingCursor(0)).isEqualTo(new KeyInputEvent("KEY_TIMEOUT"));
        assertThat(screen.periods).isEmpty();
        assertThat(screen.visibility).containsExactly(true);
    }

    /* Text alignment measures clipped Unicode text in terminal cells. */
    @Test
    public void alignsAndClipsWideCharacters()
    {
        TestScreen screen = TestScreen.create();
        Ui ui = new Ui(screen);
        ui.centreInField(10, 2, 5, "界a");
        ui.lAlignInField(10, 3, 2, "界a");
        ui.rAlignInField(10, 4, 5, "界a");
        assertThat(screen.writes).containsExactly("11,2:界a", "10,3:界", "12,4:界a");
    }

    /* Box coordinates retain the Lua interior dimensions and outside padding. */
    @Test
    public void drawsBoxAndCaptions()
    {
        TestScreen screen = TestScreen.create();
        new Ui(screen).drawTitledBox(10, 2, 4, 1, "Hi", "Bye");
        assertThat(screen.writes)
                .containsExactly(
                        "9,2: ┌",
                        "15,2:┐ ",
                        "9,4: └",
                        "15,4:┘ ",
                        "11,2:────",
                        "11,4:────",
                        "9,3: │",
                        "15,3:│ ",
                        "11,3:    ",
                        "12,2:Hi",
                        "11,4:Bye");
    }

    /* The same drawing helper supports the ASCII character set. */
    @Test
    public void drawsAsciiBox()
    {
        TestScreen screen = TestScreen.create();
        doReturn(false)
                .when(screen)
                .useUnicode();
        new Ui(screen).drawBox(0, 0, 1, 0);
        assertThat(screen.writes).containsExactly("-1,0: +", "2,0:+ ", "-1,1: +", "2,1:+ ", "1,0:-", "1,1:-");
    }
}
