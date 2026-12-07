/* C interface to the C++ display backend, for TeaVM-generated code. */
#ifndef WORDGRINDER_DISPLAY_H
#define WORDGRINDER_DISPLAY_H

#include <stdbool.h>
#include <stdint.h>

#ifdef __cplusplus
extern "C" {
#endif

extern void wg_dpy_init(const char *const*argv);

extern void wg_dpy_setcolour(float fr, float fg, float fb, float br, float bg, float bb);

extern void wg_dpy_getscreensize(int32_t * size);

/* Returns a malloc-allocated string; the caller must free it. */
extern char *wg_dpy_getkeyname(int32_t key);

extern void wg_dpy_start(int32_t width, int32_t height, int32_t fontSize,
                         const char *regularFont, const char *italicFont, const char *boldFont,
                         const char *boldItalicFont);

extern void wg_dpy_shutdown(void);

extern void wg_dpy_setattr(int32_t andmask, int32_t ormask);

extern void wg_dpy_writechar(int32_t x, int32_t y, int32_t c);

extern void wg_dpy_setcursor(int32_t x, int32_t y, bool shown);

extern void wg_dpy_clearscreen(void);

extern void wg_dpy_sync(void);

extern void wg_dpy_cleararea(int32_t x1, int32_t y1, int32_t x2, int32_t y2);

extern int32_t wg_dpy_getchar(double timeout);

extern int32_t wg_screen_width(int32_t character);

extern bool wg_screen_control(int32_t character);

extern bool wg_screen_default_unicode(void);

#ifdef __cplusplus
}
#endif

#endif
