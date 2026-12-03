from build.java import javalibrary

javalibrary(
    name="settings",
    srcitems={
        f"com/cowlark/wordgrinder/app/spillchocker/{f}": f"./{f}"
        for f in [
            "DictionarySource.java",
            "SpillchockerDocumentSetSettings.java",
            "SpillchockerGlobalSettings.java",
        ]
    },
    deps=[
        "java/com/cowlark/wordgrinder+build-info",
        "java/com/cowlark/wordgrinder/fileio",
        "third_party+org_jspecify_jspecify",
    ],
)
