/* © 2008 David Given.
 * WordGrinder is licensed under the MIT open source license. See the COPYING
 * file in this distribution for the full text.
 */

package com.cowlark.wordgrinder.document;

import com.cowlark.wordgrinder.nativeinterface.Display;
import com.cowlark.wordgrinder.utils.Injector.Inject;

import static com.cowlark.wordgrinder.document.Word.REVERSE;
import static com.cowlark.wordgrinder.document.Word.STYLE_ALL;
import static com.cowlark.wordgrinder.document.Word.UNDERLINE;
import static com.cowlark.wordgrinder.document.Word.checkOffset;

/* Draw words containing embedded styles on the active display. */
public final class WordRenderer
{
    /* Use the same display for drawing and measuring terminal cells. */
    private final Display display;

    @Inject
    public WordRenderer(Display display)
    {
        this.display = display;
    }

    /**
     * Draws a styled word through the display and returns its final attributes.
     * A -1 reverse offset disables that boundary. Selection boundaries are checked
     * before each code point, as in the original renderer. An end boundary at the end
     * of the string leaves REVERSE in the returned attributes for inter-word spacing.
     *
     * <p>If the first character continues reverse/underline from the previous word,
     * a non-breaking space is also drawn at x-1. Attributes are reset on return.
     */
    public int writeStyled(
            int x,
            int y,
            String word,
            int oldAttributes,
            int reverseOn,
            int reverseOff,
            int defaultStyle)
    {
        if (reverseOn != -1)
            checkOffset(word, reverseOn);
        if (reverseOff != -1)
            checkOffset(word, reverseOff);
        int attributes = defaultStyle;
        int mark = 0;
        boolean first = true;
        display.dpy_setattr(0, attributes);
        try
        {
            for (int i = 0; i < word.length(); )
            {
                if (i == reverseOn)
                {
                    mark = REVERSE;
                    display.dpy_setattr(0, attributes | mark);
                }
                if (i == reverseOff)
                {
                    mark = 0;
                    display.dpy_setattr(0, attributes | mark);
                }
                int codePoint = word.codePointAt(i);
                i += Character.charCount(codePoint);
                if (Character.isISOControl(codePoint))
                {
                    attributes = (codePoint & STYLE_ALL) | defaultStyle;
                    display.dpy_setattr(0, attributes | mark);
                }
                else
                {
                    if (first && (oldAttributes & (REVERSE | UNDERLINE)) != 0 &&
                            (attributes | mark) == oldAttributes)
                        display.dpy_writechar(x - 1, y, 160);
                    display.dpy_writechar(x, y, codePoint);
                    x += display.getCharacterWidth(codePoint);
                    first = false;
                }
            }
            return attributes | mark;
        }
        finally
        {
            display.dpy_setattr(0, 0);
        }
    }
}
