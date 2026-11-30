from build.java import javalibrary

javalibrary(
    name="exporter",
    srcitems={
        f"com/cowlark/wordgrinder/exporter/{f}": f"./{f}"
        for f in [
            "AbstractCallbackExporter.java",
            "Exporter.java",
            "HtmlExporter.java",
            "TextExporter.java",
        ]
    },
    deps=[
        "java/com/cowlark/wordgrinder+build-info",
        "java/com/cowlark/wordgrinder/document",
        "java/com/cowlark/wordgrinder/utils",
    ],
)
