from build.java import javalibrary

javalibrary(
    name="settings",
    srcitems={
        f"com/cowlark/wordgrinder/addons/lookandfeel/{f}": f"./{f}"
        for f in [
            "LookAndFeelGlobalSettings.java",
        ]
    },
    deps=["java/com/cowlark/wordgrinder/fileio", "third_party+org_jspecify_jspecify"],
)


# Keep the dialogue out of the settings-only library used by the model.
javalibrary(
    name="lookandfeel",
    srcitems={
        f"com/cowlark/wordgrinder/addons/lookandfeel/{f}": f"./{f}"
        for f in ["LookAndFeelAddon.java"]
    },
    deps=[
        ".+settings",
        "java/com/cowlark/wordgrinder/document",
        "java/com/cowlark/wordgrinder/eventbus",
        "java/com/cowlark/wordgrinder/nativeinterface",
        "java/com/cowlark/wordgrinder/ui",
        "java/com/cowlark/wordgrinder/utils",
    ],
)
