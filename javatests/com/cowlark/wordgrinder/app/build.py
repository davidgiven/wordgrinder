from build.junit4 import junit4
from third_party.build import ASSERTJ_DEPS, MOCKITO_DEPS
from java.com.cowlark.wordgrinder.build import GUAVA_DEPS

junit4(
    name="word-processor-test",
    srcitems={
        f"com/cowlark/wordgrinder/app/{f}": f"./{f}"
        for f in ["WordProcessorTest.java"]
    },
    deps=ASSERTJ_DEPS + MOCKITO_DEPS + GUAVA_DEPS + [
        "java/com/cowlark/wordgrinder/utils",
        "java/com/cowlark/wordgrinder/app",
        "java/com/cowlark/wordgrinder/document",
        "java/com/cowlark/wordgrinder/nativeinterface",
        "java/com/cowlark/wordgrinder/eventbus",
        "java/com/cowlark/wordgrinder/ui",
    ],
)

junit4(
    name="document-set-loader-test",
    srcitems={
        f"com/cowlark/wordgrinder/app/{f}": f"./{f}"
        for f in ["DocumentSetLoaderTest.java"]
    },
    dataitems={
        f: f"testdocs/{f}"
        for f in [
            "README-v0.1.wg", "README-v0.2.wg", "README-v0.3.3.wg",
            "README-v0.8.wg", "README-v0.4.1.wg", "README-v0.5.3.wg",
            "README-v0.6.wg", "0.6-with-clipboard.wg",
        ]
    },
    deps=ASSERTJ_DEPS + MOCKITO_DEPS + [
        "java/com/cowlark/wordgrinder/app",
        "java/com/cowlark/wordgrinder/document",
        "java/com/cowlark/wordgrinder/eventbus",
        "java/com/cowlark/wordgrinder/nativeinterface",
        "java/com/cowlark/wordgrinder/utils",
    ],
)
