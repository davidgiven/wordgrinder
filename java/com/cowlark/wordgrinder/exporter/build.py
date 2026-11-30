from build.java import javalibrary

javalibrary(
    name="exporter",
    srcitems={
        f"com/cowlark/wordgrinder/exporter/{f}": f"./{f}"
        for f in ["Exporter.java", "TextExporter.java"]
    },
    deps=["java/com/cowlark/wordgrinder/document"],
)
