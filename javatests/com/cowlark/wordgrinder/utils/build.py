from build.junit4 import junit4

from third_party.build import ASSERTJ_DEPS

junit4(
    name="tests",
    srcitems={
        f"com/cowlark/wordgrinder/utils/{f}": f"./{f}"
        for f in [
            "ArgumentParserTest.java",
            "InjectorTest.java",
        ]
    },
    deps=ASSERTJ_DEPS + ["java/com/cowlark/wordgrinder/utils"],
)
