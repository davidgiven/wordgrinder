/* © 2008 David Given.
 * WordGrinder is licensed under the MIT open source licence. See the COPYING
 * file in this distribution for the full text.
 */
package com.cowlark.wordgrinder.fileio;

import com.cowlark.wordgrinder.document.DocumentSet;
import com.cowlark.wordgrinder.document.DocumentStyle;
import java.io.BufferedInputStream;
import java.io.EOFException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.zip.InflaterInputStream;
import org.jspecify.annotations.Nullable;

/** Reads the compressed object graph of the streamz format. */
final class StreamzDecoder extends LegacyStreamDecoder
{
    /* Match the tags in fileio.lua. */
    private static final int STOP = 0;
    private static final int TABLE = 1;
    private static final int BOOLEAN_TRUE = 2;
    private static final int BOOLEAN_FALSE = 3;
    private static final int STRING = 4;
    private static final int NUMBER = 5;
    private static final int CACHE = 6;
    private static final int NEGATIVE_NUMBER = 7;
    private static final int BRIEF_WORD = 8;
    private static final int DOCUMENT_SET = 100;
    private static final int DOCUMENT = 101;
    private static final int PARAGRAPH = 102;
    private static final int WORD = 103;
    private static final int MENU = 104;

    /* The token reader sees the decompressed bytes. */
    private final InputStream input;

    private StreamzDecoder(InputStream input)
    {
        this.input = input;
    }

    static DocumentSet read(InputStream input, Map<String, DocumentStyle> styles) throws IOException
    {
        /* Decode and check the compressed stream before translating its object graph. */
        try (var payload = new BufferedInputStream(new InflaterInputStream(input)))
        {
            return new StreamzDecoder(payload).readDocumentSet(styles);
        }
    }

    /* Dispatch binary tags and decode their scalar payloads. */
    @Override
    @Nullable Object readToken(int depth) throws IOException
    {
        int tag = readUnsigned();
        return switch (tag)
        {
            case STOP -> null;
            case CACHE -> readReference(readUnsigned());
            case TABLE -> readTable(TableKind.TABLE, depth + 1);
            case DOCUMENT_SET -> readTable(TableKind.DOCUMENT_SET, depth + 1);
            case DOCUMENT -> readTable(TableKind.DOCUMENT, depth + 1);
            case PARAGRAPH -> readTable(TableKind.PARAGRAPH, depth + 1);
            case MENU -> readTable(TableKind.MENU, depth + 1);
            case WORD -> readTable(TableKind.WORD, depth + 1);
            case BOOLEAN_TRUE -> remember(true);
            case BOOLEAN_FALSE -> remember(false);
            case NUMBER -> remember(readUnsigned());
            case NEGATIVE_NUMBER -> remember(-readUnsigned());
            case STRING -> remember(readString());
            /* Words used to be objects of their own; they've been replaced with simple strings. */
            case BRIEF_WORD -> remember(string(readValue(depth + 1)));
            default -> throw new IOException("Unknown legacy document tag " + tag + ".");
        };
    }

    /* A table count uses the same integer encoding as a tag. */
    @Override
    int readCount() throws IOException
    {
        return readUnsigned();
    }

    /* Read through the zlib trailer so truncated payloads fail the load. */
    @Override
    boolean hasTrailingData() throws IOException
    {
        return input.read() != -1;
    }

    /* String lengths count bytes, including any embedded word style controls. */
    private String readString() throws IOException
    {
        int length = readUnsigned();
        byte[] bytes = input.readNBytes(length);
        if (bytes.length != length)
            throw new EOFException("Truncated legacy document string.");
        return new String(bytes, StandardCharsets.UTF_8);
    }

    /* Lua's readu8 represents integers with the original one- to six-byte UTF-8 encoding. */
    private int readUnsigned() throws IOException
    {
        int first = readByte();
        if (first < 0x80)
            return first;
        if (first < 0xc0 || first >= 0xfe)
            throw new IOException("Invalid legacy document integer.");

        /* Count the leading ones and accumulate six bits from each continuation byte. */
        int length = Integer.numberOfLeadingZeros(~(first << 24));
        int value = first & (0x7f >> length);
        for (int index = 1; index < length; index++)
        {
            int next = readByte();
            if ((next & 0xc0) != 0x80)
                throw new IOException("Invalid legacy document integer continuation.");
            value = (value << 6) | (next & 0x3f);
        }
        return value;
    }

    private int readByte() throws IOException
    {
        int value = input.read();
        if (value < 0)
            throw new EOFException("Truncated legacy document data.");
        return value;
    }
}
