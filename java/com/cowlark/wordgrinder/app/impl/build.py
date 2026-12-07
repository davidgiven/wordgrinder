from build.java import javalibrary

javalibrary(
    name="impl",
    srcitems={
        f"com/cowlark/wordgrinder/app/impl/{f}": f"./{f}"
        for f in ["WordProcessorImpl.java"]
    },
    deps=["java/com/cowlark/wordgrinder/app"],
)
