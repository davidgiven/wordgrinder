from build.java import javalibrary

from java.com.cowlark.wordgrinder.build import GUAVA_DEPS

javalibrary(
    name="app",
    srcitems={
        f"com/cowlark/wordgrinder/app/{f}": f"./{f}"
        for f in [
            "AbstractEditorAction.java",
            "ApplicationActions.java",
            "ClipboardActions.java",
            "CommandLineConversion.java",
            "DocumentSetActions.java",
            "FileIO.java",
            "FindActions.java",
            "ImportExportActions.java",
            "MenuDefinitions.java",
            "NavigationActions.java",
            "RedrawScreenAction.java",
            "ResizeScreenAction.java",
            "TemplateActions.java",
            "TerminateProgramAction.java",
            "TypingActions.java",
            "WordProcessor.java",
            "WordProcessorImpl.java",
            "autosave/AutosaveAddon.java",
            "contents/GotoAddon.java",
            "debug/DebugAddon.java",
            "directories/ConfigureDirectoriesAction.java",
            "gui/ConfigureGuiAction.java",
            "htmlexport/ConfigureHTMLExportAction.java",
            "lookandfeel/LookAndFeelAddon.java",
            "recents/RecentsAddon.java",
            "scrapbook/ScrapbookAddon.java",
            "smartquotes/SmartQuotesAddon.java",
            "spillchocker/SpellcheckerAddon.java",
            "statusbar_charstyle/StatusbarCharStyleAddon.java",
            "statusbar_pagecount/StatusbarPageCountAddon.java",
            "statusbar_position/StatusbarPositionAddon.java",
            "statusbar_wordcount/StatusbarWordCountAddon.java",
            "undo/UndoAddon.java",
        ]
    },
    deps=GUAVA_DEPS
    + [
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
        "./lookandfeel+settings",
    ],
)
