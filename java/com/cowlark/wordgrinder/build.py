from build.ab import simplerule
from build.c import clibrary, cxxprogram
from build.java import javalibrary, javaprogram
from shlex import quote

from config import (
    DEFAULT_DICTIONARY_PATH,
    FILEFORMAT,
    HAS_GLFW,
    HAS_HAIKU,
    HAS_NCURSES,
    HAS_OSX,
    HAS_XWORDGRINDER,
    IS_WINDOWS,
    VERSION,
)

GUAVA_DEPS = [
    "third_party+com_google_guava_guava",
    "third_party+com_google_guava_failureaccess",
    "third_party+com_google_errorprone_error_prone_annotations",
    "third_party+com_google_j2objc_j2objc_annotations",
]

# Expose the shared build information to command-line help and the About box.
simplerule(
    name="build-info-source",
    outs=["=BuildInfo.java"],
    commands=[
        "printf '%s' "
        + quote(
            "package com.cowlark.wordgrinder;\n"
            "/* Application version supplied by the shared build configuration. */\n"
            "public final class BuildInfo {\n"
            f'    public static final String VERSION = "{VERSION}";\n'
            f"    public static final int FILE_FORMAT = {FILEFORMAT};\n"
            f"    public static final boolean WINDOWS = {str(IS_WINDOWS).lower()};\n"
            f'    public static final String DEFAULT_DICTIONARY_PATH = "{DEFAULT_DICTIONARY_PATH}";\n'
            "    /* TODO: Supply a debug flag when Java debug builds are supported. */\n"
            "    static final boolean DEBUG = false;\n"
            "}\n"
        )
        + " > $[outs[0]]",
    ],
    label="BUILDINFO",
)

javalibrary(
    name="build-info",
    srcitems={
        f"com/cowlark/wordgrinder/{f}": ".+build-info-source"
        for f in ["BuildInfo.java"]
    },
)

# Compress and embed the bundled dictionaries only for Windows.
if IS_WINDOWS:
    simplerule(
        name="windows-dictionary",
        ins=["extras/british.dictionary", "extras/american-canadian.dictionary"],
        outs=["=windows-dictionary.jar"],
        commands=[
            "mkdir -p $[dir]/extras",
            "gzip -9nc $[ins[0]] > $[dir]/extras/british.dictionary.gz",
            "gzip -9nc $[ins[1]] > $[dir]/extras/american-canadian.dictionary.gz",
            "$(JAR) --create --no-compress --file=$[outs[0]] -C $[dir] extras",
        ],
        label="JAR",
        traits={"javalibrary"},
    )

javalibrary(
    name="main",
    deps=GUAVA_DEPS
    + [
        ".+build-info",
        "./nativeinterface",
        "./nativeinterface/teavm",
        "./eventbus",
        "./document",
        "./fileio",
        "./ui",
        "./ui+menu-settings",
        "./app",
        "./utils",
        "./app/debug+settings",
        "./app/directories+settings",
        "./app/gui+settings",
        "./app/lookandfeel+settings",
        "./app/recents+settings",
        "./app/spillchocker+settings",
    ]
    + ([".+windows-dictionary"] if IS_WINDOWS else []),
    srcitems={
        f"com/cowlark/wordgrinder/{f}": f"./{f}"
        for f in [
            "Main.java",
        ]
    },
)

javaprogram(
    name="wordgrinder",
    mainclass="com.cowlark.wordgrinder.Main",
    deps=[".+main"],
)

# Keep external compiler JARs available to the executable's manifest and sandbox.
TEAVM_EXTERNAL_DEPS = GUAVA_DEPS + [
    "third_party+org_commonmark_commonmark",
    "third_party+net_sf_kxml_kxml2",
    "third_party+org_jspecify_jspecify",
    "third_party+org_teavm_teavm_extension_apis",
    "third_party+org_teavm_teavm_extension_spi",
    "third_party+org_teavm_teavm_extension_spi_util",
    "third_party+org_ow2_asm_asm",
    "third_party+org_ow2_asm_asm_tree",
    "third_party+org_ow2_asm_asm_analysis",
    "third_party+org_ow2_asm_asm_commons",
    "third_party+org_ow2_asm_asm_util",
    "third_party+org_mozilla_rhino",
    "third_party+com_carrotsearch_hppc",
    "third_party+org_teavm_teavm_core",
    "third_party+org_teavm_teavm_tooling",
    "third_party+org_teavm_teavm_classlib",
    "third_party+org_teavm_teavm_interop",
    "third_party+org_teavm_teavm_metaprogramming_api",
    "third_party+org_teavm_teavm_relocated_libs_asm_commons",
    "third_party+org_teavm_teavm_relocated_libs_asm_util",
    "third_party+org_teavm_teavm_relocated_libs_hppc",
    "third_party+org_teavm_teavm_relocated_libs_rhino",
    "third_party+org_teavm_teavm_platform",
    "third_party+org_teavm_teavm_jso_apis",
    "third_party+org_teavm_teavm_jso_impl",
    "third_party+org_teavm_teavm_metaprogramming_impl",
    "third_party+com_jcraft_jzlib",
    "third_party+joda_time_joda_time",
    "third_party+org_teavm_teavm_relocated_libs_asm",
    "third_party+org_teavm_teavm_relocated_libs_asm_tree",
    "third_party+org_teavm_teavm_relocated_libs_asm_analysis",
    "third_party+org_teavm_teavm_jso",
]

# Share the compiler entry point and dependencies with the native probe.
TEAVM_DRIVER_MAIN = "com.cowlark.wordgrinder.teavm.TeaVMCDriver"
TEAVM_DRIVER_DEPS = TEAVM_EXTERNAL_DEPS + [
    "java/com/cowlark/wordgrinder/teavm",
    "java/com/cowlark/wordgrinder/teavm+driver",
]

# Link the compiler, reflection policy and application classes into an executable.
teavm = javaprogram(
    name="teavm-compiler",
    mainclass=TEAVM_DRIVER_MAIN,
    deps=TEAVM_DRIVER_DEPS + [".+main"],
)

# Generate self-contained TeaVM C shards for the compiler sandboxes.
teavm_native = simplerule(
    name="wordgrinder-teavm-lib-src",
    ins=[teavm],
    deps=TEAVM_EXTERNAL_DEPS,
    outs=[f"=wordgrinder-{index:02x}.c" for index in range(32)],
    commands=["$[ins[0]] com.cowlark.wordgrinder.Main $[outs]"],
    label="TEAVM",
)


# Compile each shard independently and link the archive with the native adapters.
clibrary(
    name="wordgrinder-teavm-lib",
    srcs=[teavm_native],
    deps=["./nativeinterface/teavm+native"],
    cflags=["-std=c11", "-fno-unwind-tables", "-fno-asynchronous-unwind-tables"],
)


# Link the shared TeaVM objects with the display and clipboard for each executable.
def make_wordgrinder(name, display, clipboard, deps=(), ldflags=()):
    cxxprogram(
        name="wordgrinder-" + name,
        srcs=[],
        deps=[
            ".+wordgrinder-teavm-lib",
            display,
            "third_party/clip+clip_" + clipboard,
        ]
        + list(deps),
        ldflags=list(ldflags),
    )


if HAS_NCURSES:
    make_wordgrinder("ncurses", "src/c/arch/ncurses", "none")

if IS_WINDOWS:
    windows_libraries = ["-lole32", "-lshlwapi", "-lwindowscodecs", "-lrpcrt4"]
    make_wordgrinder(
        "wincon",
        "src/c/arch/win32/console",
        "none",
        deps=["src/c/arch/win32"],
        ldflags=["-mconsole"] + windows_libraries,
    )
    if HAS_GLFW:
        make_wordgrinder(
            "glfw-windows",
            "src/c/arch/glfw",
            "win",
            deps=["src/c/arch/win32"],
            ldflags=[
                "-static",
                "-static-libgcc",
                "-static-libstdc++",
                "-lssp",
                "-mwindows",
                "-lopengl32",
                "-lgdi32",
            ]
            + windows_libraries,
        )

if HAS_XWORDGRINDER:
    make_wordgrinder("glfw-x11", "src/c/arch/glfw", "x11")

if HAS_OSX:
    make_wordgrinder(
        "glfw-osx",
        "src/c/arch/glfw",
        "osx",
        ldflags=["-framework Cocoa", "-framework OpenGL"],
    )

if HAS_HAIKU:
    make_wordgrinder("glfw-haiku", "src/c/arch/glfw", "none", ldflags=["-lGL"])
