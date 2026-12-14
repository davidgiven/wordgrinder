from build.java import javalibrary

from java.com.cowlark.wordgrinder.build import GUAVA_DEPS

javalibrary(
    name="fileio",
    srcitems={
        f"com/cowlark/wordgrinder/fileio/{f}": f"./{f}"
        for f in [
            "AtomicFileWriter.java",
            "DumpFields.java",
            "Dumpable.java",
            "DumpableValue.java",
            "Dumper.java",
            "RemainingDumpables.java",
            "TMagic.java",
            "Undumper.java",
        ]
    },
    deps=GUAVA_DEPS + ["third_party+org_jspecify_jspecify"],
)


# Compile the document codecs separately because the model uses the metadata library.
javalibrary(
    name="stream-codecs",
    srcitems={
        f"com/cowlark/wordgrinder/fileio/{f}": f"./{f}"
        for f in [
            "DocumentClipboard.java",
            "DocumentSetLoader.java",
            "DocumentSetSaver.java",
            "LegacyStreamDecoder.java",
            "StreamDecoder.java",
            "StreamtDecoder.java",
            "StreamtEncoder.java",
            "StreamzDecoder.java",
        ]
    },
    deps=[
        ".+fileio",
        "java/com/cowlark/wordgrinder+build-info",
        "java/com/cowlark/wordgrinder/document",
        "java/com/cowlark/wordgrinder/exporter",
        "java/com/cowlark/wordgrinder/importer",
        "java/com/cowlark/wordgrinder/nativeinterface",
        "java/com/cowlark/wordgrinder/utils",
    ],
)
