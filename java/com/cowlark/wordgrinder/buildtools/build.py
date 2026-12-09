from build.java import javalibrary

javalibrary(
    name="command-processor",
    srcitems={
        f"com/cowlark/wordgrinder/buildtools/{f}": f"./{f}"
        for f in ["CommandProcessor.java"]
    },
)
