from build.java import javalibrary

javalibrary(
    name="settings",
    srcitems={
        f"com/cowlark/wordgrinder/settings/{f}": f"./{f}"
        for f in [
            "AutosaveDocumentSetSettings.java",
            "DebugGlobalSettings.java",
            "DictionarySource.java",
            "DirectoriesGlobalSettings.java",
            "DocumentSetSettings.java",
            "GlobalSettings.java",
            "GuiGlobalSettings.java",
            "HtmlExportDocumentSetSettings.java",
            "LookAndFeelGlobalSettings.java",
            "RecentsGlobalSettings.java",
            "ScrapbookDocumentSetSettings.java",
            "SmartQuotesDocumentSetSettings.java",
            "SpillchockerDocumentSetSettings.java",
            "SpillchockerGlobalSettings.java",
            "StatusbarPageCountDocumentSetSettings.java",
        ]
    },
    deps=[
        "java/com/cowlark/wordgrinder+build-info",
        "third_party+org_jspecify_jspecify",
        "java/com/cowlark/wordgrinder/fileio",
    ],
)
