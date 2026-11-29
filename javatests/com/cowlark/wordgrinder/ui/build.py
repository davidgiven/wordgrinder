from build.junit4 import junit4
from third_party.build import ASSERTJ_DEPS, MOCKITO_DEPS

junit4(
    name="action-test",
    srcitems={
        f"com/cowlark/wordgrinder/ui/{f}": f"./{f}"
        for f in ["ActionTest.java"]
    },
    deps=ASSERTJ_DEPS + [
        "java/com/cowlark/wordgrinder/ui",
        "java/com/cowlark/wordgrinder/utils",
    ],
)

junit4(
    name="widget-test",
    srcitems={
        f"com/cowlark/wordgrinder/ui/{f}": f"./{f}"
        for f in ["WidgetTest.java"]
    },
    deps=ASSERTJ_DEPS + [
        "java/com/cowlark/wordgrinder/ui",
        "java/com/cowlark/wordgrinder/nativeinterface",
    ],
)

junit4(
    name="ui-test",
    srcitems={
        f"com/cowlark/wordgrinder/ui/{f}": f"./{f}"
        for f in ["UiTest.java", "TestScreen.java"]
    },
    deps=ASSERTJ_DEPS + MOCKITO_DEPS + [
        "java/com/cowlark/wordgrinder/ui",
        "java/com/cowlark/wordgrinder/nativeinterface",
        "third_party+org_jspecify_jspecify",
    ],
)

junit4(
    name="form-test",
    srcitems={
        f"com/cowlark/wordgrinder/ui/{f}": f"./{f}"
        for f in ["FormTest.java", "TestScreen.java"]
    },
    deps=ASSERTJ_DEPS + MOCKITO_DEPS + [
        "java/com/cowlark/wordgrinder/ui",
        "java/com/cowlark/wordgrinder/nativeinterface",
        "third_party+org_jspecify_jspecify",
    ],
)

junit4(
    name="wrapped-label-test",
    srcitems={
        f"com/cowlark/wordgrinder/ui/{f}": f"./{f}"
        for f in ["WrappedLabelWidgetTest.java", "TestScreen.java"]
    },
    deps=ASSERTJ_DEPS + MOCKITO_DEPS + [
        "java/com/cowlark/wordgrinder/ui",
        "java/com/cowlark/wordgrinder/document",
        "java/com/cowlark/wordgrinder/eventbus",
        "java/com/cowlark/wordgrinder/nativeinterface",
        "third_party+org_jspecify_jspecify",
    ],
)

junit4(
    name="menu-tree-test",
    srcitems={
        f"com/cowlark/wordgrinder/ui/{f}": f"./{f}"
        for f in ["MenuTreeTest.java", "TestScreen.java"]
    },
    deps=ASSERTJ_DEPS + MOCKITO_DEPS + [
        "java/com/cowlark/wordgrinder/ui",
        "java/com/cowlark/wordgrinder/document",
        "java/com/cowlark/wordgrinder/eventbus",
        "java/com/cowlark/wordgrinder/nativeinterface",
        "java/com/cowlark/wordgrinder/utils",
    ],
)
