package com.cowlark.wordgrinder.eventbus;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import org.junit.Test;
import java.util.ArrayList;
import java.util.List;

/**
 * Regression tests for typed event dispatch, listener registration, and async batching.
 */
public final class EventBusTest
{
    @Test
    public void typedDispatchAndTokens()
    {
        EventBus bus = new EventBus();
        List<Integer> values = new ArrayList<>();
        EventToken first = bus.addEventListener(Changed.class, event -> values.add(event.value));
        EventToken second = bus.addEventListener(
                Changed.class, (event, token) -> {
                    values.add(event.value * 10);
                    bus.removeEventListener(token);
                });
        assertThat(second).isNotSameAs(first);
        bus.fireEvent(new Idle());
        bus.fireEvent(new SpecialChanged());
        assertThat(values).isEmpty();
        bus.fireEvent(new Changed(2));
        assertThat(values).containsExactlyInAnyOrder(2, 20);
        values.clear();
        bus.fireEvent(new Changed(3));
        assertThat(values).containsExactly(3);
        bus.removeEventListener(first);
        bus.removeEventListener(first);
        bus.fireEvent(new Changed(4));
        assertThat(values).containsExactly(3);
    }

    @Test
    public void changesDuringDispatch()
    {
        EventBus bus = new EventBus();
        List<String> calls = new ArrayList<>();
        List<EventToken> tokens = new ArrayList<>();
        tokens.add(bus.addEventListener(
                Changed.class, (event, token) -> {
                    calls.add("first");
                    bus.removeEventListener(token);
                    bus.removeEventListener(tokens.get(1));
                    bus.addEventListener(Changed.class, next -> calls.add("new"));
                }));
        tokens.add(bus.addEventListener(Changed.class, event -> calls.add("removed")));
        bus.fireEvent(new Changed(1));
        assertThat(calls).containsExactly("first");
        bus.fireEvent(new Changed(2));
        assertThat(calls).containsExactly("first", "new");
    }

    @Test
    public void batchingAndRequeue()
    {
        EventBus bus = new EventBus();
        List<Integer> values = new ArrayList<>();
        bus.addEventListener(
                Changed.class, event -> {
                    values.add(event.value);
                    if (event.value == 2)
                        bus.fireAsyncEvent(new Changed(3));
                });
        bus.fireAsyncEvent(new Changed(1));
        bus.fireAsyncEvent(new Changed(2));
        assertThat(values).isEmpty();
        bus.flushAsyncEvents();
        assertThat(values).containsExactly(2, 3);
        bus.flushAsyncEvents();
        assertThat(values).hasSize(2);
    }

    @Test
    public void reentrantDispatchAndIsolation()
    {
        EventBus bus = new EventBus();
        EventBus other = new EventBus();
        List<Integer> values = new ArrayList<>();
        EventToken token = bus.addEventListener(
                Changed.class, event -> {
                    values.add(event.value);
                    if (event.value == 1)
                        bus.fireEvent(new Changed(2));
                });
        other.removeEventListener(token);
        other.fireEvent(new Changed(0));
        bus.fireEvent(new Changed(1));
        assertThat(values).containsExactly(1, 2);
    }

    @Test
    public void exceptionsLeaveOtherEventsQueued()
    {
        EventBus bus = new EventBus();
        List<String> calls = new ArrayList<>();
        bus.addEventListener(
                Changed.class, event -> {
                    throw new IllegalStateException();
                });
        bus.addEventListener(Idle.class, event -> calls.add("idle"));
        bus.fireAsyncEvent(new Changed(1));
        bus.fireAsyncEvent(new Idle());
        assertThatExceptionOfType(IllegalStateException.class).isThrownBy(bus::flushAsyncEvents);
        assertThat(calls).isEmpty();
        bus.flushAsyncEvents();
        assertThat(calls).containsExactly("idle");
    }

    @Test
    public void drawWordListenersCanUpdateTheRenderingPayload()
    {
        EventBus bus = new EventBus();
        DrawWordEvent event = new DrawWordEvent("word", 2, 8, true);
        bus.addEventListener(
                DrawWordEvent.class, payload -> {
                    assertThat(payload.word).isEqualTo("word");
                    assertThat(payload.oldStyle).isEqualTo(2);
                    assertThat(payload.currentStyle).isEqualTo(8);
                    assertThat(payload.firstWord).isTrue();
                    payload.word = "replacement";
                    payload.oldStyle = 0;
                    payload.currentStyle |= 32;
                    payload.firstWord = false;
                });
        bus.fireEvent(event);
        assertThat(event.word).isEqualTo("replacement");
        assertThat(event.oldStyle).isEqualTo(0);
        assertThat(event.currentStyle).isEqualTo(40);
        assertThat(event.firstWord).isFalse();
    }

    private static class Changed extends Event
    {
        final int value;

        Changed(int value)
        {
            this.value = value;
        }
    }

    private static final class SpecialChanged extends Changed
    {
        SpecialChanged()
        {
            super(0);
        }
    }

    private static final class Idle extends Event
    {
    }
}
