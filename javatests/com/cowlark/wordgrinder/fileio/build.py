from build.junit4 import junit4

from third_party.build import ASSERTJ_DEPS, MOCKITO_DEPS

junit4(
    name="dumper-test",
    srcitems={
        f"com/cowlark/wordgrinder/fileio/{f}": f"./{f}" for f in ["DumperTest.java"]
    },
    deps=ASSERTJ_DEPS + ["java/com/cowlark/wordgrinder/fileio"],
)

junit4(
    name="undumper-test",
    srcitems={
        f"com/cowlark/wordgrinder/fileio/{f}": f"./{f}" for f in ["UndumperTest.java"]
    },
    deps=ASSERTJ_DEPS + ["java/com/cowlark/wordgrinder/fileio"],
)


junit4(
    name="document-set-loader-test",
    srcitems={
        f"com/cowlark/wordgrinder/fileio/{f}": f"./{f}"
        for f in ["DocumentSetLoaderTest.java"]
    },
    dataitems={
        f: f"testdocs/{f}"
        for f in [
            "README-v0.1.wg",
            "README-v0.2.wg",
            "README-v0.3.3.wg",
            "README-v0.8.wg",
            "README-v0.4.1.wg",
            "README-v0.5.3.wg",
            "README-v0.6.wg",
            "README-v0.6-v6.wg",
            "README-v0.7.2.wg",
            "README-v0.8.crlf.wg",
            "0.6-with-clipboard.wg",
        ]
    },
    deps=ASSERTJ_DEPS
    + MOCKITO_DEPS
    + [
        "java/com/cowlark/wordgrinder/fileio+stream-codecs",
        "java/com/cowlark/wordgrinder/document",
        "java/com/cowlark/wordgrinder/eventbus",
        "java/com/cowlark/wordgrinder/nativeinterface",
        "java/com/cowlark/wordgrinder/utils",
    ],
)
