from build.ab import export
from build.junit4 import junit4

from config import IS_WINDOWS
from java.com.cowlark.wordgrinder.build import GUAVA_DEPS
from third_party.build import ASSERTJ_DEPS, MOCKITO_DEPS

# Share the editor fixture's dependencies across its regression tests.
EDITOR_TEST_DEPS = (
    ASSERTJ_DEPS
    + MOCKITO_DEPS
    + GUAVA_DEPS
    + [
        "java/com/cowlark/wordgrinder/utils",
        "java/com/cowlark/wordgrinder/app",
        "java/com/cowlark/wordgrinder/document",
        "java/com/cowlark/wordgrinder/settings",
        "java/com/cowlark/wordgrinder/nativeinterface",
        "java/com/cowlark/wordgrinder/eventbus",
        "java/com/cowlark/wordgrinder/ui",
        "java/com/cowlark/wordgrinder+build-info",
    ]
    + (["java/com/cowlark/wordgrinder+windows-dictionary"] if IS_WINDOWS else [])
)

junit4(
    name="word-processor-test",
    srcitems={
        f"com/cowlark/wordgrinder/app/{f}": f"./{f}"
        for f in ["WordProcessorTest.java", "WordProcessorTestSupport.java"]
    },
    deps=EDITOR_TEST_DEPS,
)

junit4(
    name="settings-test",
    srcitems={
        f"com/cowlark/wordgrinder/app/{f}": f"./{f}" for f in ["SettingsTest.java"]
    },
    deps=ASSERTJ_DEPS
    + [
        "third_party+org_jspecify_jspecify",
        "java/com/cowlark/wordgrinder/fileio",
        "java/com/cowlark/wordgrinder/settings",
        "java/com/cowlark/wordgrinder/app/debug+settings",
        "java/com/cowlark/wordgrinder/app/directories+settings",
        "java/com/cowlark/wordgrinder/app/gui+settings",
        "java/com/cowlark/wordgrinder/app/lookandfeel+settings",
        "java/com/cowlark/wordgrinder/app/recents+settings",
        "java/com/cowlark/wordgrinder/app/autosave+settings",
        "java/com/cowlark/wordgrinder/app/scrapbook+settings",
        "java/com/cowlark/wordgrinder/app/smartquotes+settings",
        "java/com/cowlark/wordgrinder/app/spillchocker+settings",
        "java/com/cowlark/wordgrinder/app/statusbar_pagecount+settings",
    ],
)


# Keep one JUnit class per fixed issue, with a shared editor fixture.
REGRESSION_CLASSES = [
    "InsertSpaceWithStyleHintTest",
    "LineDownIntoStyleTest",
    "LineUpTest",
    "SimpleEditingTest",
    "WeirdnessCannotSaveSettingsTest",
    "WeirdnessCombiningWordsTest",
    "WeirdnessDeleteWordTest",
    "WeirdnessDeletionWithMultipleSpacesTest",
    "WeirdnessDocumentRenameTest",
    "WeirdnessDocumentsetDefaultNameTest",
    "WeirdnessEndOfLinesTest",
    "WeirdnessForwardDeleteTest",
    "WeirdnessGlobalsAppliedOnStartupTest",
    "WeirdnessMissingClipboardTest",
    "WeirdnessReplacingWordsTest",
    "WeirdnessSaveNewDocumentTest",
    "WeirdnessSplittingLinesBeforeSpaceTest",
    "WeirdnessStrayControlCharInExportTest",
    "WeirdnessStyleBleedingOnDeletionTest",
    "WeirdnessStyledClipboardTest",
    "WeirdnessStylingUnicodeTest",
    "WeirdnessUpgrade06WithClipboardTest",
    "WeirdnessWordLeftFromEndOfLineTest",
    "WeirdnessWordLeftOnFirstWordInDocTest",
    "WeirdnessWordRightToLastWordInDocTest",
]
regression_tests = []
for test_class in REGRESSION_CLASSES:
    regression_tests.append(
        junit4(
            name=test_class,
            srcitems={
                f"com/cowlark/wordgrinder/app/{f}": f"./{f}"
                for f in [f"{test_class}.java", "WordProcessorTestSupport.java"]
            },
            dataitems=(
                {"0.6-with-clipboard.wg": "testdocs/0.6-with-clipboard.wg"}
                if test_class == "WeirdnessUpgrade06WithClipboardTest"
                else {}
            ),
            deps=EDITOR_TEST_DEPS,
        )
    )

export(name="regression-tests", deps=regression_tests)
