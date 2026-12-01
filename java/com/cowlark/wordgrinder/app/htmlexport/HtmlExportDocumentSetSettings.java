package com.cowlark.wordgrinder.app.htmlexport;

import com.cowlark.wordgrinder.fileio.Dumpable;

/**
 * Inline HTML tags stored in the document set.
 */
public class HtmlExportDocumentSetSettings
{
    /* Use the same keys and defaults as Lua's exporter. */
    @Dumpable("underline_on")
    public String underlineOn = "<u>";
    @Dumpable("underline_off")
    public String underlineOff = "</u>";
    @Dumpable("italic_on")
    public String italicOn = "<i>";
    @Dumpable("italic_off")
    public String italicOff = "</i>";
    @Dumpable("bold_on")
    public String boldOn = "<b>";
    @Dumpable("bold_off")
    public String boldOff = "</b>";
}
