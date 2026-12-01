from build.junit4 import junit4
from third_party.build import ASSERTJ_DEPS, MOCKITO_DEPS

junit4(
    name="html-importer-test",
    srcitems={
        f"com/cowlark/wordgrinder/importer/{f}": f"./{f}"
        for f in ["HtmlImporterTest.java"]
    },
    deps=ASSERTJ_DEPS + MOCKITO_DEPS + ["java/com/cowlark/wordgrinder/importer"],
)
