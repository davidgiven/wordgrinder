package com.cowlark.wordgrinder.app;

import java.time.LocalDateTime;

import static java.lang.Math.max;

/* Formats local timestamps for recovery filenames and scrapbook entries. */
final class FilenameTimestamp
{
    private FilenameTimestamp()
    {
    }

    /* Preserve the fixed uuuu-MM-dd.HHmm layout using ASCII digits. */
    static String now()
    {
        LocalDateTime time = LocalDateTime.now();
        int year = time.getYear();
        String sign = year < 0 ? "-" : year > 9999 ? "+" : "";
        return sign + padded(Math.abs(year), 4)
                + "-" + padded(time.getMonthValue(), 2)
                + "-" + padded(time.getDayOfMonth(), 2)
                + "." + padded(time.getHour(), 2)
                + padded(time.getMinute(), 2);
    }

    /* Pad short fields to their minimum widths. */
    private static String padded(int value, int width)
    {
        String digits = Integer.toString(value);
        return "0".repeat(max(0, width - digits.length())) + digits;
    }
}
