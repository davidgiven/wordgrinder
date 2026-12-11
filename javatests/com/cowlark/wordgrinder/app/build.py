from build.junit4 import junit4

from config import IS_WINDOWS
from java.com.cowlark.wordgrinder.build import GUAVA_DEPS
from third_party.build import ASSERTJ_DEPS, MOCKITO_DEPS

junit4(
    name="tests",
    srcitems={
        f"com/cowlark/wordgrinder/app/{f}": f"./{f}"
        for f in [
            "InsertSpaceWithStyleHintTest.java",
            "LineDownIntoStyleTest.java",
            "LineUpTest.java",
            "SettingsTest.java",
            "SimpleEditingTest.java",
            "WeirdnessCannotSaveSettingsTest.java",
            "WeirdnessCombiningWordsTest.java",
            "WeirdnessDeleteWordTest.java",
            "WeirdnessDeletionWithMultipleSpacesTest.java",
            "WeirdnessDocumentRenameTest.java",
            "WeirdnessDocumentsetDefaultNameTest.java",
            "WeirdnessEndOfLinesTest.java",
            "WeirdnessForwardDeleteTest.java",
            "WeirdnessGlobalsAppliedOnStartupTest.java",
            "WeirdnessMissingClipboardTest.java",
            "WeirdnessReplacingWordsTest.java",
            "WeirdnessSaveNewDocumentTest.java",
            "WeirdnessSplittingLinesBeforeSpaceTest.java",
            "WeirdnessStrayControlCharInExportTest.java",
            "WeirdnessStyleBleedingOnDeletionTest.java",
            "WeirdnessStyledClipboardTest.java",
            "WeirdnessStylingUnicodeTest.java",
            "WeirdnessUpgrade06WithClipboardTest.java",
            "WeirdnessWordLeftFromEndOfLineTest.java",
            "WeirdnessWordLeftOnFirstWordInDocTest.java",
            "WeirdnessWordRightToLastWordInDocTest.java",
            "WordProcessorTest.java",
            "WordProcessorTestSupport.java",
        ]
    },
    dataitems={"0.6-with-clipboard.wg": "testdocs/0.6-with-clipboard.wg"},
    deps=(
        ASSERTJ_DEPS
        + MOCKITO_DEPS
        + GUAVA_DEPS
        + [
            "third_party+org_jspecify_jspecify",
            "java/com/cowlark/wordgrinder/fileio",
            "java/com/cowlark/wordgrinder/utils",
            "java/com/cowlark/wordgrinder/app",
            "java/com/cowlark/wordgrinder/document",
            "java/com/cowlark/wordgrinder/settings",
            "java/com/cowlark/wordgrinder/nativeinterface",
            "java/com/cowlark/wordgrinder/eventbus",
            "java/com/cowlark/wordgrinder/ui",
            "java/com/cowlark/wordgrinder+build-info",
            "java/com/cowlark/wordgrinder/app/impl",
        ]
        + (["java/com/cowlark/wordgrinder+windows-dictionary"] if IS_WINDOWS else [])
    ),
)
