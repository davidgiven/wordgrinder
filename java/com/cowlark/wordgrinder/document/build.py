from build.java import javalibrary

from java.com.cowlark.wordgrinder.build import GUAVA_DEPS

javalibrary(
    name="document",
    srcitems={
        f"com/cowlark/wordgrinder/document/{f}": f"./{f}"
        for f in [
            "Document.java",
            "DocumentSet.java",
            "DocumentSetAddOns.java",
            "Paragraph.java",
            "Position.java",
            "Word.java",
            "DocumentStyle.java",
            "DocumentStylesSupplier.java",
            "GlobalSettings.java",
        ]
    },
    deps=GUAVA_DEPS
    + [
        "java/com/cowlark/wordgrinder/utils",
        "java/com/cowlark/wordgrinder/eventbus",
        "third_party+org_jspecify_jspecify",
        "java/com/cowlark/wordgrinder/nativeinterface",
        "java/com/cowlark/wordgrinder/fileio",
        "java/com/cowlark/wordgrinder/ui+menu-settings",
        "java/com/cowlark/wordgrinder/app/autosave+settings",
        "java/com/cowlark/wordgrinder/app/htmlexport+settings",
        "java/com/cowlark/wordgrinder/app/scrapbook+settings",
        "java/com/cowlark/wordgrinder/app/smartquotes+settings",
        "java/com/cowlark/wordgrinder/app/statusbar_pagecount+settings",
        "java/com/cowlark/wordgrinder/app/debug+settings",
        "java/com/cowlark/wordgrinder/app/directories+settings",
        "java/com/cowlark/wordgrinder/app/gui+settings",
        "java/com/cowlark/wordgrinder/app/lookandfeel+settings",
        "java/com/cowlark/wordgrinder/app/recents+settings",
        "java/com/cowlark/wordgrinder/app/spillchocker+settings",
    ],
)
