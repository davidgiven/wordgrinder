from build.junit4 import junit4

from third_party.build import ASSERTJ_DEPS, MOCKITO_DEPS

junit4(
    name="html-exporter-test",
    srcitems={
        f"com/cowlark/wordgrinder/exporter/{f}": f"./{f}"
        for f in ["HtmlExporterTest.java"]
    },
    deps=ASSERTJ_DEPS + MOCKITO_DEPS + ["java/com/cowlark/wordgrinder/exporter"],
)


# Compile and run one test class per format, with the shared fixture.
for format_name, test_source in [
    ("latex", "LatexExporterTest.java"),
    ("markdown", "MarkdownExporterTest.java"),
    ("opendocument", "OpenDocumentExporterTest.java"),
    ("org", "OrgExporterTest.java"),
    ("rtf", "RtfExporterTest.java"),
    ("text", "TextExporterTest.java"),
    ("troff", "TroffExporterTest.java"),
]:
    junit4(
        name=f"{format_name}-exporter-test",
        srcitems={
            f"com/cowlark/wordgrinder/exporter/{f}": f"./{f}"
            for f in [test_source, "ExporterTestFixture.java"]
        },
        deps=ASSERTJ_DEPS + MOCKITO_DEPS + ["java/com/cowlark/wordgrinder/exporter"],
    )
