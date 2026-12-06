#ifndef WORDGRINDER_MINGW_UCHAR_H
#define WORDGRINDER_MINGW_UCHAR_H

#include <errno.h>
#include <uchar.h>
#include <windows.h>

/* TeaVM passes complete UTF-8 buffers and uses MSVCRT's integer mbstate_t to hold a surrogate. */
static inline size_t c16rtomb(char* output, char16_t unit, mbstate_t* state)
{
    wchar_t units[2] = {unit, 0};
    int count = 1;
    if (!output)
    {
        *state = 0;
        return 1;
    }

    /* Save the high surrogate until the next call can supply its partner. */
    if (*state)
    {
        units[0] = (wchar_t)*state;
        units[1] = unit;
        count = 2;
        *state = 0;
    }
    else if (unit >= 0xd800 && unit <= 0xdbff)
    {
        *state = unit;
        return 0;
    }

    /* Windows validates the pairing and encodes the resulting Unicode character. */
    int written = WideCharToMultiByte(CP_UTF8, WC_ERR_INVALID_CHARS, units, count, output, 4, NULL, NULL);
    if (written)
        return (size_t)written;
    errno = EILSEQ;
    return (size_t)-1;
}

static inline size_t mbrtoc16(char16_t* output, const char* input, size_t size, mbstate_t* state)
{
    /* Return the second code unit before consuming any more input. */
    if (*state)
    {
        if (output)
            *output = (char16_t)*state;
        *state = 0;
        return (size_t)-3;
    }

    if (!size)
        return (size_t)-2;
    unsigned char lead = (unsigned char)input[0];
    int width = lead < 0x80 ? 1 : lead < 0xe0 ? 2 : lead < 0xf0 ? 3 : 4;
    if (size < (size_t)width)
        return (size_t)-2;

    /* Convert one complete sequence and retain its low surrogate if present. */
    wchar_t units[2];
    int count = MultiByteToWideChar(CP_UTF8, MB_ERR_INVALID_CHARS, input, width, units, 2);
    if (!count)
    {
        errno = EILSEQ;
        return (size_t)-1;
    }
    if (output)
        *output = units[0];
    if (count == 2)
        *state = units[1];
    return lead ? (size_t)width : 0;
}
#endif
