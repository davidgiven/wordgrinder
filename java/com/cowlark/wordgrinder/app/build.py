from build.java import javalibrary

from java.com.cowlark.wordgrinder.build import GUAVA_DEPS

javalibrary(
    name="app",
    processors={
        "com.cowlark.wordgrinder.buildtools.CommandProcessor":
            "java/com/cowlark/wordgrinder/buildtools+command-processor",
    },
    srcitems={
        f"com/cowlark/wordgrinder/app/{f}": f"./{f}"
        for f in [
            "AbstractEditorAction.java",
            "ApplicationActions.java",
            "AutosaveAddon.java",
            "ClipboardActions.java",
            "CommandLineConversion.java",
            "DebugAddon.java",
            "DirectoriesAddon.java",
            "DocumentSetActions.java",
            "DocumentStyles.java",
            "FilenameTimestamp.java",
            "FileActions.java",
            "FindActions.java",
            "GotoAddon.java",
            "GuiAddon.java",
            "HtmlExportAddon.java",
            "ImportExportActions.java",
            "LookAndFeelAddon.java",
            "MenuDefinitions.java",
            "NavigationActions.java",
            "RecentsAddon.java",
            "RedrawScreenAction.java",
            "ResizeScreenAction.java",
            "ScrapbookAddon.java",
            "SmartQuotesAddon.java",
            "SpellcheckerAddon.java",
            "StatusbarCharStyleAddon.java",
            "StatusbarPageCountAddon.java",
            "StatusbarPositionAddon.java",
            "StatusbarWordCountAddon.java",
            "TemplateActions.java",
            "TerminateProgramAction.java",
            "TypingActions.java",
            "UndoAddon.java",
            "WordProcessor.java",
        ]
    },
    deps=GUAVA_DEPS
    + [
        "third_party+org_luaj_luaj_jse",
        "java/com/cowlark/wordgrinder+build-info",
        "java/com/cowlark/wordgrinder/document",
        "java/com/cowlark/wordgrinder/settings",
        "java/com/cowlark/wordgrinder/fileio+stream-codecs",
        "java/com/cowlark/wordgrinder/importer",
        "java/com/cowlark/wordgrinder/exporter",
        "java/com/cowlark/wordgrinder/nativeinterface",
        "java/com/cowlark/wordgrinder/eventbus",
        "java/com/cowlark/wordgrinder/ui",
        "java/com/cowlark/wordgrinder/utils",
    ],
)
