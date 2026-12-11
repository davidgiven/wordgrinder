from build.junit4 import junit4

from third_party.build import ASSERTJ_DEPS, MOCKITO_DEPS

junit4(
    name="tests",
    srcitems={
        f"com/cowlark/wordgrinder/ui/{f}": f"./{f}"
        for f in [
            "ActionTest.java",
            "FormTest.java",
            "MenuTreeTest.java",
            "TestScreen.java",
            "UiTest.java",
            "WidgetTest.java",
            "WrappedLabelWidgetTest.java",
        ]
    },
    deps=ASSERTJ_DEPS
    + MOCKITO_DEPS
    + [
        "java/com/cowlark/wordgrinder/ui",
        "java/com/cowlark/wordgrinder/utils",
        "java/com/cowlark/wordgrinder/nativeinterface",
        "third_party+org_jspecify_jspecify",
        "java/com/cowlark/wordgrinder/document",
        "java/com/cowlark/wordgrinder/eventbus",
    ],
)
