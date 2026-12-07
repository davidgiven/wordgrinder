from build.junit4 import junit4

from java.com.cowlark.wordgrinder.build import GUAVA_DEPS
from third_party.build import ASSERTJ_DEPS, MOCKITO_DEPS

junit4(
    name="main-test",
    srcitems={f"com/cowlark/wordgrinder/{f}": f"./{f}" for f in ["MainTest.java"]},
    deps=ASSERTJ_DEPS
    + MOCKITO_DEPS
    + GUAVA_DEPS
    + [
        "java/com/cowlark/wordgrinder/utils",
        "java/com/cowlark/wordgrinder+main",
        "java/com/cowlark/wordgrinder+build-info",
        "java/com/cowlark/wordgrinder/document",
        "java/com/cowlark/wordgrinder/settings",
        "java/com/cowlark/wordgrinder/nativeinterface",
        "java/com/cowlark/wordgrinder/eventbus",
    ],
)
