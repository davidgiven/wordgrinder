from build.junit4 import junit4

from third_party.build import ASSERTJ_DEPS, MOCKITO_DEPS

for name, source in [
    ("html", "HtmlImporterTest.java"),
    ("markdown", "MarkdownImporterTest.java"),
    ("opendocument", "OpenDocumentImporterTest.java"),
    ("text", "TextImporterTest.java"),
]:
    junit4(
        name=f"{name}-importer-test",
        srcitems={
            f"com/cowlark/wordgrinder/importer/{f}": f"./{f}"
            for f in [source, "ImporterTestFixture.java"]
        },
        dataitems=(
            {"testdoc.odt": "testdocs/testdoc.odt"} if name == "opendocument" else {}
        ),
        deps=ASSERTJ_DEPS + MOCKITO_DEPS + ["java/com/cowlark/wordgrinder/importer"],
    )
