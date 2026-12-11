"""Build and run JVM tests with JUnit4, sharing the runner dependencies."""

from pathlib import Path
from shlex import quote
import re

from build.ab import Rule, Targets, TargetsMap, error, filenameof
from build.java import javalibrary, mavenjar
from build.utils import collectattrs, filenamesmatchingof, test
from build.zip import zip


JUNIT = mavenjar(name="junit4", artifact="junit:junit:4.13.2", cwd="build")
HAMCREST = mavenjar(name="hamcrest", artifact="org.hamcrest:hamcrest-core:1.3", cwd="build")

@Rule
def junit4(
    self, name, srcitems: TargetsMap = {}, deps: Targets = [], testclasses=None,
    dataitems: TargetsMap = {},
):
    """Compile srcitems and run its test classes through JUnitCore.

    Helpers can be included in srcitems without being run. Set testclasses explicitly
    for other class names or generated sources. Runtime dependencies, including
    transitive Java libraries and Maven artifacts, are taken from javalibrary.
    Data items map classpath resource names to files or single-output targets.
    """
    if testclasses is None:
        testclasses = []
        for filename in sorted(filenamesmatchingof(srcitems.values(), "*Test.java")):
            source = Path(filename).read_text()
            package = re.search(r"^\s*package\s+([\w.]+)\s*;", source, re.MULTILINE)
            prefix = package.group(1) + "." if package else ""
            testclasses.append(prefix + Path(filename).stem)
    if not testclasses:
        error("junit4 requires at least one test class")

    classes = javalibrary(
        name=self.localname + "_classes",
        srcitems=srcitems,
        deps=deps + [JUNIT, HAMCREST],
    )
    classes.materialise()
    classpath = collectattrs(targets=[classes], name="caller_deps", initial=[classes])

    # Add test resources to the runtime classpath under their declared names.
    if dataitems:
        resources = zip(
            name=self.localname + "_resources",
            items=dataitems,
            extension="jar",
        )
        classpath = [*classpath, resources]

    # Start Mockito as an agent only when the test opts into its dependencies.
    agent = ""
    for dependency in classpath:
        if dependency.name == "third_party/+org_mockito_mockito_core":
            agent = quote("-javaagent:" + filenameof(dependency))
            break

    # Capture both output streams, replaying them only when the runner fails.
    test_arguments = " ".join(quote(classname) for classname in testclasses)
    test(
        replaces=self,
        ins=classpath,
        commands=[
            f"if $(JAVA) {agent} "
            "-cp '$[\":\".join(filenamesof(ins))]' "
            f"org.junit.runner.JUnitCore {test_arguments} > $[dir]/junit.log 2>&1\n"
            "then\n"
            "    :\n"
            "else\n"
            "    status=$?\n"
            "    cat $[dir]/junit.log\n"
            '    exit "$status"\n'
            "fi",
        ],
    )
