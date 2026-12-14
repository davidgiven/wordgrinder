from build.ab import simplerule
from build.java import javalibrary

from java.com.cowlark.wordgrinder.build import GUAVA_DEPS

# This extension runs inside the compiler, not inside the application.
javalibrary(
    name="classes",
    srcitems={
        f"com/cowlark/wordgrinder/teavm/{f}": f"./{f}"
        for f in [
            "WordGrinderResourcesPolicy.java",
            "DumpableReflectionPolicy.java",
        ]
    },
    deps=[
        "java/com/cowlark/wordgrinder+build-info",
        "third_party+org_teavm_teavm_extension_apis",
        "third_party+org_teavm_teavm_extension_spi",
        "third_party+org_teavm_teavm_extension_spi_util",
    ],
)

simplerule(
    name="teavm",
    ins=[
        ".+classes",
        "./META-INF/services/org.teavm.extension.spi.reflection.ReflectionPolicy",
        "./META-INF/services/org.teavm.extension.spi.resources.ResourcesPolicy",
    ],
    outs=["=reflection-policy.jar"],
    commands=[
        "cp $[ins[0]] $[outs[0]]",
        "$(JAR) --update --file=$[outs[0]] "
        "-C java/com/cowlark/wordgrinder/teavm "
        "META-INF/services",
    ],
    label="JAR",
    traits={"javalibrary"},
)

# Compile the driver separately from the compiler policies.
javalibrary(
    name="driver",
    srcitems={
        f"com/cowlark/wordgrinder/teavm/{f}": f"./{f}"
        for f in [
            "TeaVMCDriver.java",
            "ShardedCOutput.java",
        ]
    },
    deps=GUAVA_DEPS + [
        "third_party+org_teavm_teavm_core",
        "third_party+org_teavm_teavm_tooling",
    ],
)
