from build.java import javalibrary

javalibrary(
    name="importer",
    srcitems={
        f"com/cowlark/wordgrinder/importer/{f}": f"./{f}"
        for f in [
            "AbstractImporter.java",
            "HtmlEntities.java",
            "HtmlImporter.java",
            "Importer.java",
            "TextImporter.java",
        ]
    },
    deps=["java/com/cowlark/wordgrinder/document"],
)
