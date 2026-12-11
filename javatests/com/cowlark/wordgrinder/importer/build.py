from build.junit4 import junit4

from third_party.build import ASSERTJ_DEPS, MOCKITO_DEPS

junit4(
    name="tests",
    srcitems={
        f"com/cowlark/wordgrinder/importer/{f}": f"./{f}"
        for f in [
            "HtmlImporterTest.java",
            "ImporterTestFixture.java",
            "MarkdownImporterTest.java",
            "OpenDocumentImporterTest.java",
            "TextImporterTest.java",
        ]
    },
    dataitems={"testdoc.odt": "testdocs/testdoc.odt"},
    deps=ASSERTJ_DEPS
    + MOCKITO_DEPS + ["java/com/cowlark/wordgrinder/importer"],
)
