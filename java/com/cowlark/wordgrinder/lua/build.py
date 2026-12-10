from build.java import javalibrary

javalibrary(
    name="lua",
    srcitems={
        f"com/cowlark/wordgrinder/lua/{f}": f"./{f}"
        for f in ["LuaContext.java", "LuaOsLibrary.java"]
    },
    deps=[
        "java/com/cowlark/wordgrinder/nativeinterface",
        "java/com/cowlark/wordgrinder/utils",
        "third_party+org_jspecify_jspecify",
        "third_party+org_luaj_luaj_jse",
    ],
)
