from build.ab import simplerule
from build.c import cprogram
from build.java import javalibrary, javaprogram

from java.com.cowlark.wordgrinder.build import (
    TEAVM_DRIVER_DEPS,
    TEAVM_DRIVER_MAIN,
    TEAVM_EXTERNAL_DEPS,
)

javalibrary(
    name="concat-classes",
    srcitems={f"com/cowlark/wordgrinder/tools/{f}": f"./{f}" for f in ["Concat.java"]},
    deps=[
        "java/com/cowlark/wordgrinder/fileio+stream-codecs",
        "java/com/cowlark/wordgrinder/nativeinterface/teavm",
        "java/com/cowlark/wordgrinder/utils",
    ],
)

# Use the shared document reflection policy when compiling the tool.
javaprogram(
    name="concat-compiler",
    mainclass=TEAVM_DRIVER_MAIN,
    deps=TEAVM_DRIVER_DEPS + [".+concat-classes"],
)

simplerule(
    name="concat-generated",
    ins=[".+concat-compiler"],
    deps=TEAVM_EXTERNAL_DEPS,
    outs=["=concat.c"],
    commands=["$[ins[0]] com.cowlark.wordgrinder.tools.Concat $[outs[0]]"],
    label="TEAVM",
)

# Link the headless executable without the display or clipboard adapters.
cprogram(
    name="concat",
    srcs=[".+concat-generated"],
    deps=[
        "java/com/cowlark/wordgrinder/nativeinterface/teavm/display.h",
        "java/com/cowlark/wordgrinder/nativeinterface/teavm/mingw-uchar.h",
    ],
    cflags=[
        "-std=c11",
        "-fno-unwind-tables",
        "-fno-asynchronous-unwind-tables",
        "-Ijava/com/cowlark/wordgrinder/nativeinterface/teavm",
    ],
    ldflags=["-lm"],
)
