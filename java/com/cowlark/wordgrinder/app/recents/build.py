from build.java import javalibrary

javalibrary(
    name="settings",
    srcitems={
        f"com/cowlark/wordgrinder/app/recents/{f}": f"./{f}"
        for f in [
            "RecentsGlobalSettings.java",
        ]
    },
    deps=["third_party+org_jspecify_jspecify"],
)
