package com.cowlark.wordgrinder.fileio;

import org.junit.Test;
import java.io.PrintWriter;
import java.io.StringWriter;
import java.util.LinkedHashMap;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

public final class DumperTest
{
    private static String dump(Object object)
    {
        StringWriter output = new StringWriter();
        new Dumper().dump(object, new PrintWriter(output));
        return output.toString();
    }

    @Test
    public void onlyAnnotatedInstanceFieldsAreWrittenIncludingInheritedPrivateFields()
    {
        assertThat(dump(new Child())).isEqualTo(".alpha: 7\n.zebra: \"hello\"\n");
    }

    @Test
    public void recordFieldsAndExplicitNamesAreSupported()
    {
        assertThat(dump(new Value("value", false))).isEqualTo(".enabled: false\n.oldname: \"value\"\n");
    }

    @Test
    public void nestedValuesUseDottedPathsAndOneBasedIndices()
    {
        LinkedHashMap<String, Object> values = new LinkedHashMap<String, Object>();
        values.put("z", new int[]{2, 3});
        values.put("a", List.of(new Value("first", true), new Value("second", false)));
        values.put("_transient", "ignored");
        assertThat(dump(values))
                .isEqualTo(".a.1.enabled: true\n.a.1.oldname: \"first\"\n" +
                        ".a.2.enabled: false\n.a.2.oldname: \"second\"\n.z.1: 2\n.z.2: 3\n");
    }

    @Test
    public void stringsUseTheOriginalEscapesAndKeepUnicodeAndStyleCodes()
    {
        assertThat(dump("a\"b\\c\nd\ré😀\u0011")).isEqualTo(": \"a\\\"b\\\\c\\nd\\ré😀\u0011\"\n");
    }

    @Test
    public void scalarValuesAndEmptyObjectsAreSupported()
    {
        assertThat(dump(true)).isEqualTo(": true\n");
        assertThat(dump(Long.MIN_VALUE)).isEqualTo(": -9223372036854775808\n");
        assertThat(dump(Long.MAX_VALUE)).isEqualTo(": 9223372036854775807\n");
        assertThat(dump(new Object())).isEqualTo("");
        assertThat(dump(new String[0])).isEqualTo("");
    }

    @Test
    public void sharedObjectsCanBeRepeatedButCyclesAreRejected()
    {
        Value repeated = new Value("x", true);
        assertThat(dump(List.of(repeated, repeated)))
                .isEqualTo(dump(List.of(new Value("x", true), new Value("x", true))));
        LinkedHashMap<String, Object> cyclic = new LinkedHashMap<String, Object>();
        cyclic.put("self", cyclic);
        assertThatExceptionOfType(IllegalArgumentException.class).isThrownBy(() -> dump(cyclic));
    }

    @Test
    public void invalidNumbersAndMapKeysAreRejected()
    {
        assertThatExceptionOfType(IllegalArgumentException.class).isThrownBy(() -> dump(Double.NaN));
        assertThatExceptionOfType(IllegalArgumentException.class).isThrownBy(() -> dump(Double.POSITIVE_INFINITY));
        assertThatExceptionOfType(IllegalArgumentException.class).isThrownBy(() -> dump(1.0));
        assertThatExceptionOfType(IllegalArgumentException.class).isThrownBy(() -> dump(1.5f));
        assertThatExceptionOfType(IllegalArgumentException.class).isThrownBy(() -> dump(java.util.Map.of(1, "value")));
    }

    private static class Parent
    {
        @Dumpable private int alpha = 7;
        private String ignored = "not saved";
    }

    private static final class Child extends Parent
    {
        @Dumpable private static String staticField = "not saved";
        @Dumpable private String zebra = "hello";
        @Dumpable private String absent;
    }

    private record Value(@Dumpable("oldname") String name, @Dumpable boolean enabled)
    {
    }
}
