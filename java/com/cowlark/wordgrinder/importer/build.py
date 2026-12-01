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
            "MarkdownImporter.java",
            "OpenDocumentImporter.java",
            "TextImporter.java",
        ]
    },
    deps=[
        "java/com/cowlark/wordgrinder/document",
        "third_party+org_commonmark_commonmark",
        "third_party+net_sf_kxml_kxml2",
    ],
)
