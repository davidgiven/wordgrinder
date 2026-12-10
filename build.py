from build.ab import export
from config import (
    TEST_BINARY,
    VERSION,
    BUILDTYPE,
    HAS_OSX,
    HAS_GLFW,
    HAS_XWORDGRINDER,
    HAS_HAIKU,
    IS_WINDOWS,
)

export(
    name="javatests",
    deps=[
        "javatests/com/cowlark/wordgrinder+main-test",
        "javatests/com/cowlark/wordgrinder/app+word-processor-test",
        "javatests/com/cowlark/wordgrinder/app+regression-tests",
        "javatests/com/cowlark/wordgrinder/utils+argument-parser-test",
        "javatests/com/cowlark/wordgrinder/utils+injector-test",
        "javatests/com/cowlark/wordgrinder/nativeinterface/teavm+cstring-test",
        "javatests/com/cowlark/wordgrinder/document+word-test",
        "javatests/com/cowlark/wordgrinder/document+paragraph-test",
        "javatests/com/cowlark/wordgrinder/document+paragraph-render-test",
        "javatests/com/cowlark/wordgrinder/ui+widget-test",
        "javatests/com/cowlark/wordgrinder/ui+wrapped-label-test",
        "javatests/com/cowlark/wordgrinder/ui+ui-test",
        "javatests/com/cowlark/wordgrinder/ui+form-test",
        "javatests/com/cowlark/wordgrinder/ui+menu-tree-test",
        "javatests/com/cowlark/wordgrinder/ui+action-test",
        "javatests/com/cowlark/wordgrinder/app+settings-test",
        "javatests/com/cowlark/wordgrinder/fileio+document-set-loader-test",
        "javatests/com/cowlark/wordgrinder/exporter+html-exporter-test",
        "javatests/com/cowlark/wordgrinder/importer+markdown-importer-test",
        "javatests/com/cowlark/wordgrinder/importer+opendocument-importer-test",
        "javatests/com/cowlark/wordgrinder/importer+text-importer-test",
        "javatests/com/cowlark/wordgrinder/importer+html-importer-test",
        "javatests/com/cowlark/wordgrinder/exporter+latex-exporter-test",
        "javatests/com/cowlark/wordgrinder/exporter+markdown-exporter-test",
        "javatests/com/cowlark/wordgrinder/exporter+opendocument-exporter-test",
        "javatests/com/cowlark/wordgrinder/exporter+org-exporter-test",
        "javatests/com/cowlark/wordgrinder/exporter+rtf-exporter-test",
        "javatests/com/cowlark/wordgrinder/exporter+text-exporter-test",
        "javatests/com/cowlark/wordgrinder/exporter+troff-exporter-test",
        "javatests/com/cowlark/wordgrinder/fileio+dumper-test",
        "javatests/com/cowlark/wordgrinder/fileio+undumper-test",
        "javatests/com/cowlark/wordgrinder/eventbus+eventbus-test",
    ],
)

export(
    name="all",
    items={
        "bin/wordgrinder-lua$(EXT)": TEST_BINARY,
        "bin/wordgrinder$(EXT)": (
            "java/com/cowlark/wordgrinder+wordgrinder-wincon"
            if IS_WINDOWS
            else "java/com/cowlark/wordgrinder+wordgrinder-ncurses"
        ),
        "bin/wordgrinder-concat$(EXT)": "java/com/cowlark/wordgrinder/tools+concat"
    }
    | (
        {
            "bin/xwordgrinder-lua": "src/c+wordgrinder-glfw-x11",
            "bin/xwordgrinder": "java/com/cowlark/wordgrinder+wordgrinder-glfw-x11",
        }
        if HAS_XWORDGRINDER
        else {}
    )
    | (
        {
            "bin/wordgrinder-haiku-lua": "src/c+wordgrinder-glfw-haiku",
            "bin/wordgrinder-haiku": "java/com/cowlark/wordgrinder+wordgrinder-glfw-haiku",
        }
        if HAS_HAIKU
        else {}
    )
    | (
        {
            "bin/wordgrinder-osx": "java/com/cowlark/wordgrinder+wordgrinder-glfw-osx",
            "bin/wordgrinder-osx-lua": "src/c+wordgrinder-glfw-osx",
            "bin/wordgrinder-osx-ncurses": "java/com/cowlark/wordgrinder+wordgrinder-ncurses",
            "bin/wordgrinder-osx-ncurses-lua": "src/c+wordgrinder-ncurses",
            "bin/wordgrinder-osx.app.zip": "src/c+wordgrinder_app",
            f"bin/WordGrinder-{VERSION}-setup.pkg": "src/c+wordgrinder_pkg",
        }
        if HAS_OSX
        else {}
    )
    | (
        {
            "bin/wordgrinder-windows$(EXT)": "java/com/cowlark/wordgrinder+wordgrinder-glfw-windows",
            "bin/wordgrinder-windows-lua$(EXT)": "src/c+wordgrinder-glfw-windows",
            f"bin/WordGrinder-{VERSION}-setup.exe": "src/c/arch/win32+installer",
        }
        if IS_WINDOWS and HAS_GLFW
        else {}
    )
    | (
        {
            "bin/wordgrinder-wincon$(EXT)": "java/com/cowlark/wordgrinder+wordgrinder-wincon",
            "bin/wordgrinder-wincon-lua$(EXT)": "src/c+wordgrinder-wincon",
        }
        if IS_WINDOWS
        else {}
    )
    | (
        {f"bin/xwordgrinder.1": "extras+xwordgrinder.1"}
        if BUILDTYPE in {"unix", "osx"}
        else {}
    )
    | (
        {"bin/wordgrinder.1": "extras+wordgrinder.1"}
        if BUILDTYPE in {"unix", "osx"}
        else {}
    ),
    deps=["tests", ".+javatests", "src/lua+typecheck"],
)
