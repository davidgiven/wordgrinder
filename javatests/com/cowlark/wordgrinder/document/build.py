from build.junit4 import junit4

from java.com.cowlark.wordgrinder.build import GUAVA_DEPS
from third_party.build import ASSERTJ_DEPS, MOCKITO_DEPS

junit4(
    name="word-test",
    srcitems={
        f"com/cowlark/wordgrinder/document/{f}": f"./{f}" for f in ["WordTest.java"]
    },
    deps=ASSERTJ_DEPS + ["java/com/cowlark/wordgrinder/document"],
)

junit4(
    name="word-renderer-test",
    srcitems={
        f"com/cowlark/wordgrinder/document/{f}": f"./{f}"
        for f in ["WordRendererTest.java"]
    },
    deps=ASSERTJ_DEPS
    + MOCKITO_DEPS
    + [
        "java/com/cowlark/wordgrinder/document",
        "java/com/cowlark/wordgrinder/nativeinterface",
        "third_party+org_jspecify_jspecify",
    ],
)

junit4(
    name="paragraph-test",
    srcitems={
        f"com/cowlark/wordgrinder/document/{f}": f"./{f}"
        for f in ["ParagraphTest.java"]
    },
    deps=ASSERTJ_DEPS
    + MOCKITO_DEPS
    + GUAVA_DEPS
    + [
        "java/com/cowlark/wordgrinder/document",
        "java/com/cowlark/wordgrinder/eventbus",
        "java/com/cowlark/wordgrinder/nativeinterface",
    ],
)

junit4(
    name="paragraph-render-test",
    srcitems={
        f"com/cowlark/wordgrinder/document/{f}": f"./{f}"
        for f in ["ParagraphRenderTest.java"]
    },
    deps=ASSERTJ_DEPS
    + MOCKITO_DEPS
    + GUAVA_DEPS
    + [
        "java/com/cowlark/wordgrinder/document",
        "java/com/cowlark/wordgrinder/eventbus",
        "java/com/cowlark/wordgrinder/nativeinterface",
        "third_party+org_jspecify_jspecify",
    ],
)
