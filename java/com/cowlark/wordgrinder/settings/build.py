from build.java import javalibrary

javalibrary(
    name="settings",
    srcitems={
        f"com/cowlark/wordgrinder/settings/{f}": f"./{f}"
        for f in ["GlobalSettings.java"]
    },
    deps=[
        "third_party+org_jspecify_jspecify",
        "java/com/cowlark/wordgrinder/fileio",
        "java/com/cowlark/wordgrinder/app/debug+settings",
        "java/com/cowlark/wordgrinder/app/directories+settings",
        "java/com/cowlark/wordgrinder/app/gui+settings",
        "java/com/cowlark/wordgrinder/app/lookandfeel+settings",
        "java/com/cowlark/wordgrinder/app/recents+settings",
        "java/com/cowlark/wordgrinder/app/spillchocker+settings",
    ],
)
