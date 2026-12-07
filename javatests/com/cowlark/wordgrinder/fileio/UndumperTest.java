package com.cowlark.wordgrinder.fileio;

import org.junit.Test;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.PrintWriter;
import java.io.StringReader;
import java.io.StringWriter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.fail;

public final class UndumperTest
{
    /**
     * Runs the same reflection checks in a TeaVM C executable.
     */
    public static void main(String[] args) throws IOException
    {
        UndumperTest tests = new UndumperTest();
        tests.restoresScalarsInheritedPrivateFieldsAndEscapes();
        tests.constructsNestedObjectsAndTypedContainers();
        tests.unknownNestedPathsAndRawValuesSurviveRepeatedRoundTrips();
        tests.nearestRemainingFieldOwnsRelativeUnknownPaths();
        tests.roundTripsOneOffsetFields();
        tests.roundTripsExplicitEnumNumbers();
        System.out.println("Undumper TeaVM checks passed");
    }

    private static void load(Object target, String text) throws IOException
    {
        new Undumper().undump(target, new BufferedReader(new StringReader(text)));
    }

    private static String dump(Object target)
    {
        /* Capture character output directly, without an encoding conversion. */
        StringWriter output = new StringWriter();
        new Dumper().dump(target, new PrintWriter(output));
        return output.toString();
    }

    /* Translate opted-in fields in both directions, including the unset sentinel. */
    @Test
    public void roundTripsOneOffsetFields() throws IOException
    {
        Offsets offsets = new Offsets();
        String text = ".cp: 1\n.unchanged: 4\n.wide: 2147483648\n";
        assertThat(dump(offsets)).isEqualTo(text);

        /* Load one-based offsets and retain the default for the omitted mark. */
        Offsets loaded = new Offsets();
        load(loaded, text.replace(".cp: 1", ".cp: 3"));
        assertThat(loaded.cursor).isEqualTo(2);
        assertThat(loaded.mark).isEqualTo(-1);
        assertThat(loaded.unchanged).isEqualTo(4);
        assertThat(loaded.wide).isEqualTo(Integer.MAX_VALUE);

        /* Older dumps may still contain an explicit zero for an unset mark. */
        loaded.mark = 2;
        load(loaded, ".mark: 0\n");
        assertThat(loaded.mark).isEqualTo(-1);
    }

    /* Use sparse, out-of-order numbers so an ordinal-based implementation fails. */
    @Test
    public void roundTripsExplicitEnumNumbers() throws IOException
    {
        Modes modes = new Modes();
        assertThat(dump(modes)).isEqualTo(".mode: 12\n");
        load(modes, ".mode: -3\n");
        assertThat(modes.mode).isSameAs(Mode.SECOND);
        assertThat(dump(modes)).isEqualTo(".mode: -3\n");
    }

    /* An undeclared number must not be accepted as an ordinal. */
    @Test
    public void rejectsUnknownEnumNumber()
    {
        assertThatExceptionOfType(IllegalArgumentException.class)
                .isThrownBy(() -> load(new Modes(), ".mode: 1\n"))
                .withMessageContaining(".mode");
    }

    @Test
    public void restoresScalarsInheritedPrivateFieldsAndEscapes() throws IOException
    {
        Data data = new Data();
        load(
                data,
                ".renamed: \"a\\\"b\\\\c\\nd\\ré😀\u0011\"\n.count: 7\n.enabled: true\n" +
                        ".character: \"é\"\n.small: -128\n.middle: 32767\n.large: 9223372036854775807\n");
        assertThat(((Parent) data).name).isEqualTo("a\"b\\c\nd\ré😀\u0011");
        assertThat(data.count).isEqualTo(7);
        assertThat(data.enabled).isTrue();
        assertThat(data.character).isEqualTo('é');
        assertThat(data.small).isEqualTo(Byte.MIN_VALUE);
        assertThat(data.middle).isEqualTo(Short.MAX_VALUE);
        assertThat(data.large).isEqualTo(Long.valueOf(Long.MAX_VALUE));
    }

    @Test
    public void constructsNestedObjectsAndTypedContainers() throws IOException
    {
        Data data = new Data();
        load(
                data,
                ".child.text: \"hello\"\n.children.2.text: \"second\"\n" +
                        ".children.1.text: \"first\"\n.numbers.answer: 42\n.values.2: 8\n.values" +
                        ".1: 7\n");
        assertThat(data.child.text).isEqualTo("hello");
        assertThat(data.children.get(0).text).isEqualTo("first");
        assertThat(data.children.get(1).text).isEqualTo("second");
        assertThat(data.numbers.get("answer")).isEqualTo(Integer.valueOf(42));
        assertThat(data.values).containsExactly(7, 8);
    }

    @Test
    public void unknownNestedPathsAndRawValuesSurviveRepeatedRoundTrips() throws IOException
    {
        String text = ".child.future.deep: \"a\\\\b\\n😀\"\n.child.text: \"known\"\n" +
                ".count: 4\n.future.number: -01200\n.future.truth: false\n";
        Data data = new Data();
        load(data, text);
        assertThat(((Parent) data).remaining)
                .isEqualTo(Map.of(
                        ".child.future.deep",
                        "\"a\\\\b\\n😀\"",
                        ".future.number",
                        "-01200",
                        ".future.truth",
                        "false"));
        String first = dump(data);
        Data copy = new Data();
        load(copy, first);
        assertThat(dump(copy)).isEqualTo(first);
        assertThat(first).contains(".future.number: -01200\n");
        assertThat(first).contains(".child.future.deep: \"a\\\\b\\n😀\"\n");
    }

    @Test
    public void nearestRemainingFieldOwnsRelativeUnknownPaths() throws IOException
    {
        Owner owner = new Owner();
        load(owner, ".nested.text: \"known\"\n.nested.extra.deep: 17\n.root: true\n");
        assertThat(owner.nested.remaining).isEqualTo(Map.of(".extra.deep", "17"));
        assertThat(owner.remaining).isEqualTo(Map.of(".root", "true"));
        assertThat(dump(owner)).isEqualTo(".nested.extra.deep: 17\n.nested.text: \"known\"\n.root: true\n");
    }

    @Test
    public void missingPropertiesRetainDefaultsAndExistingNestedObjects() throws IOException
    {
        Data data = new Data();
        data.count = 12;
        data.child = new Child();
        Child child = data.child;
        load(data, ".child.text: \"hello\"\n");
        assertThat(data.count).isEqualTo(12);
        assertThat(data.child).isSameAs(child);
    }

    @Test
    public void malformedValuesConflictingPathsAndInvalidAssignmentsAreErrors()
    {
        for (String text : List.of(
                "garbage\n",
                ".x: nil\n",
                ".x: \"bad\\q\"\n",
                ".x: 1\n.x: 2\n",
                ".x: 1\n.x.y: 2\n",
                ".x.y: 1\n.x: 2\n",
                ".x..y: 1\n",
                ".count: 2147483648\n",
                ".count: 1.5\n",
                ".count: 1e3\n",
                ".small: 128\n",
                ".middle: -32769\n",
                ".large: 9223372036854775808\n",
                ".enabled: 1\n",
                ".values.0: 1\n"))
            assertThatExceptionOfType(IllegalArgumentException.class)
                    .as("%s", text)
                    .isThrownBy(() -> load(new Data(), text));
        assertThatExceptionOfType(IllegalArgumentException.class).isThrownBy(() -> load(new Child(),
                ".unknown.path: 7\n"));
    }

    @Test
    public void finalScalarFieldsAndConflictingRemainingEntriesAreErrors()
    {
        assertThatExceptionOfType(IllegalArgumentException.class).isThrownBy(() -> load(new Immutable(1),
                ".count: 2\n"));
        Local local = new Local();
        local.text = "known";
        local.remaining = Map.of(".text", "\"stale\"");
        assertThatExceptionOfType(IllegalArgumentException.class).isThrownBy(() -> dump(local));
    }

    @Test
    public void malformedRemainingEntriesAndInvalidAnnotationsAreErrors()
    {
        Local local = new Local();
        for (String key : List.of(".x..y", ".x.", ".x: y", ".x\ny"))
        {
            local.remaining = Map.of(key, "7");
            assertThatExceptionOfType(IllegalArgumentException.class).isThrownBy(() -> dump(local));
        }
        local.remaining = Map.of(".x", "not a value");
        assertThatExceptionOfType(IllegalArgumentException.class).isThrownBy(() -> dump(local));
        local.remaining = Map.of(".text.nested", "7");
        local.text = "scalar";
        assertThatExceptionOfType(IllegalArgumentException.class).isThrownBy(() -> dump(local));
        assertThatExceptionOfType(IllegalArgumentException.class).isThrownBy(() -> dump(new WrongRemainingType()));
        assertThatExceptionOfType(IllegalArgumentException.class).isThrownBy(() -> load(new WrongRemainingType(),
                ".x: 7\n"));
    }

    @Test
    public void callerReadersAreNotClosed() throws IOException
    {
        BufferedReader input = new BufferedReader(new StringReader(".count: 1\n"))
        {
            @Override
            public void close()
            {
                fail("Caller owns input");
            }
        };
        new Undumper().undump(new Data(), input);
    }

    private enum Mode
    {
        @DumpableValue(12) FIRST,
        @DumpableValue(-3) SECOND
    }

    private static final class Modes
    {
        @Dumpable
        Mode mode = Mode.FIRST;
    }

    /* Include an aliased index, a sentinel and an ordinary scalar. */
    private static final class Offsets
    {
        @Dumpable(value = "cp", oneOffset = true)
        int cursor;
        @Dumpable(oneOffset = true)
        int mark = -1;
        @Dumpable
        int unchanged = 4;
        @Dumpable(oneOffset = true)
        int wide = Integer.MAX_VALUE;
    }

    private static class Parent
    {
        @Dumpable("renamed") private String name;
        @RemainingDumpables private Map<String, String> remaining = new LinkedHashMap<>();
    }

    private static final class Data extends Parent
    {
        @Dumpable
        int count;
        @Dumpable
        boolean enabled;
        @Dumpable
        char character;
        @Dumpable
        byte small;
        @Dumpable
        short middle;
        @Dumpable
        Long large;
        @Dumpable
        Child child;
        @Dumpable
        List<Child> children = new ArrayList<>();
        @Dumpable
        Map<String, Integer> numbers;
        @Dumpable
        int[] values;
    }

    private static final class Child
    {
        @Dumpable
        String text;
    }

    private static final class Local
    {
        @Dumpable
        String text;
        @RemainingDumpables
        Map<String, String> remaining;
    }

    private static final class Owner
    {
        @Dumpable
        Local nested = new Local();
        @RemainingDumpables
        Map<String, String> remaining = new LinkedHashMap<>();
    }

    private record Immutable(@Dumpable int count)
    {
    }

    private static final class WrongRemainingType
    {
        @RemainingDumpables
        Map<String, Integer> remaining;
    }
}
