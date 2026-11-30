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
