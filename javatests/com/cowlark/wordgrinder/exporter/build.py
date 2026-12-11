from build.junit4 import junit4

from third_party.build import ASSERTJ_DEPS, MOCKITO_DEPS

junit4(
    name="tests",
    srcitems={
        f"com/cowlark/wordgrinder/exporter/{f}": f"./{f}"
        for f in [
            "ExporterTestFixture.java",
            "HtmlExporterTest.java",
            "LatexExporterTest.java",
            "MarkdownExporterTest.java",
            "OpenDocumentExporterTest.java",
            "OrgExporterTest.java",
            "RtfExporterTest.java",
            "TextExporterTest.java",
            "TroffExporterTest.java",
        ]
    },
    deps=ASSERTJ_DEPS
    + MOCKITO_DEPS + ["java/com/cowlark/wordgrinder/exporter"],
)
