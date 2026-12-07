package com.cowlark.wordgrinder.app;

import com.cowlark.wordgrinder.document.Document;
import com.cowlark.wordgrinder.document.DocumentStyle;
import com.cowlark.wordgrinder.nativeinterface.Screen;
import com.cowlark.wordgrinder.settings.GlobalSettings;
import com.cowlark.wordgrinder.settings.LookAndFeelGlobalSettings;
import com.cowlark.wordgrinder.ui.Command;
import com.cowlark.wordgrinder.ui.VoidAction;
import com.cowlark.wordgrinder.utils.Injector;

import static java.lang.Math.max;
import static java.lang.Math.min;

/* Resize the paper and set the current document's wrap width. */
public class ResizeScreenAction implements VoidAction
{
    private final WordProcessor wordProcessor;
    private final Screen screen;
    private final GlobalSettings globalSettings;

    @Injector.Inject
    public ResizeScreenAction(WordProcessor wordProcessor, Screen screen, GlobalSettings globalSettings)
    {
        this.wordProcessor = wordProcessor;
        this.screen = screen;
        this.globalSettings = globalSettings;
    }

    @Override
    @Command
    public void execute()
    {
        execute(screen.getScreenSize()[0]);
    }

    /* Find the widest style name in screen columns, as in the Lua margin controller. */
    private int styleMarginWidth()
    {
        int width = 0;
        for (DocumentStyle style : wordProcessor
                .getDocumentStyles()
                .values())
            width = max(width, screen.getStringWidth(style.name()));
        return width;
    }

    /* Centre the paper and reserve two extra columns for a visible margin. */
    int execute(int width)
    {
        LookAndFeelGlobalSettings settings = globalSettings.lookandfeel;
        int maximumWidth = settings.enabled ? min(width, settings.maxwidth) : width;
        Document document = wordProcessor.getCurrentDocument();

        /* Recalculate the margin for the active document, including after edits and loads. */
        document.margin = switch (document.viewMode)
        {
            case PARAGRAPH_STYLES -> styleMarginWidth();
            case PARAGRAPH_NUMBERS -> Integer
                    .toString(document.paragraphs.size())
                    .length();
            case WORD_COUNTS -> 3;
            case HIDDEN -> 0;
        };

        /* Wrap the paper with room for the margin on each side. */
        int centredMargin = (width - maximumWidth) / 2;
        int paperMargin = document.margin > 0 ? max(document.margin + 2, centredMargin) : centredMargin;
        document.wrap(width - 2 * paperMargin, settings.fullstopspaces);
        return paperMargin;
    }
}
