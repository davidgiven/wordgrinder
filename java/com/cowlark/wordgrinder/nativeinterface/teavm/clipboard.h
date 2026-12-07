#ifndef WORDGRINDER_CLIPBOARD_H
#define WORDGRINDER_CLIPBOARD_H
#include <stdint.h>
#ifdef __cplusplus
extern "C" {
#endif

extern void wg_clipboard_init(void);

extern void wg_clipboard_clear(void);

/* Snapshot owns both formats copied under one clipboard lock. */
extern void *wg_clipboard_get(void);

extern int32_t wg_clipboard_length(void *snapshot, int32_t format);

/* The snapshot owns this buffer. TeaVM imports it as an unqualified Address. */
extern char *wg_clipboard_data(void *snapshot, int32_t format);

extern void wg_clipboard_release(void *snapshot);

extern void wg_clipboard_set(const char *text, int32_t text_length, const char *data, int32_t data_length);

#ifdef __cplusplus
}
#endif
#endif
