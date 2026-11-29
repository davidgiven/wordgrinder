from build.junit4 import junit4
from third_party.build import ASSERTJ_DEPS

junit4(
    name="eventbus-test",
    srcitems={
        f"com/cowlark/wordgrinder/eventbus/{f}": f"./{f}"
        for f in ["EventBusTest.java"]
    },
    deps=ASSERTJ_DEPS + ["java/com/cowlark/wordgrinder/eventbus"],
)
