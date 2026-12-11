from build.junit4 import junit4

from java.com.cowlark.wordgrinder.build import GUAVA_DEPS
from third_party.build import ASSERTJ_DEPS, MOCKITO_DEPS

junit4(
    name="tests",
    srcitems={
        f"com/cowlark/wordgrinder/document/{f}": f"./{f}"
        for f in [
            "ParagraphRenderTest.java",
            "ParagraphTest.java",
            "WordRendererTest.java",
            "WordTest.java",
        ]
    },
    deps=ASSERTJ_DEPS
    + MOCKITO_DEPS
    + GUAVA_DEPS
    + [
        "java/com/cowlark/wordgrinder/document",
        "java/com/cowlark/wordgrinder/nativeinterface",
        "third_party+org_jspecify_jspecify",
        "java/com/cowlark/wordgrinder/eventbus",
    ],
)
