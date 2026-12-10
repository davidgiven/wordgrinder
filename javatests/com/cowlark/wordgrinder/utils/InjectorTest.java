package com.cowlark.wordgrinder.utils;

import com.cowlark.wordgrinder.utils.Injector.Inject;
import com.cowlark.wordgrinder.utils.Injector.Provider;
import org.junit.After;
import org.junit.Before;
import org.junit.Test;
import java.lang.reflect.InvocationTargetException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

public class InjectorTest
{
    /* Keep the shared cache empty at the start and end of each test. */
    @Before
    @After
    public void resetInjector()
    {
        Injector.resetForTesting();
    }

    /* Defer the back reference until its target is available in the injector cache. */
    @Test
    public void providerBreaksConstructorCycle()
    {
        LazyFirst first = Injector.create(LazyFirst.class);
        LazySecond second = first.second.get();

        /* Both directions use the same instances as ordinary injection. */
        assertThat(second.first).isSameAs(first);
        assertThat(first.second.get()).isSameAs(second);
        assertThat(Injector.create(LazySecond.class)).isSameAs(second);
    }

    /* A provider called inside the constructor still participates in cycle detection. */
    @Test
    public void providerCalledTooEarlyReportsCycle()
    {
        assertThatThrownBy(() -> Injector.create(EagerProvider.class))
                .isInstanceOf(RuntimeException.class)
                .cause()
                .isInstanceOf(InvocationTargetException.class)
                .cause()
                .isInstanceOf(IllegalStateException.class);
    }

    /* Reject self-injection and cycles that pass through a second type. */
    @Test
    public void rejectsRecursiveConstructorDependencies()
    {
        String prefix = "Recursive constructor dependency: ";
        String self = SelfDependent.class.getName();
        String first = First.class.getName();
        String second = Second.class.getName();

        /* Include the repeated type at the end of each chain. */
        assertThatExceptionOfType(IllegalStateException.class)
                .isThrownBy(() -> Injector.create(SelfDependent.class))
                .withMessage(prefix + self + " -> " + self);
        assertThatExceptionOfType(IllegalStateException.class)
                .isThrownBy(() -> Injector.create(First.class))
                .withMessage(prefix + first + " -> " + second + " -> " + first);
    }

    /* Select the annotated constructor and resolve both direct and transitive dependencies. */
    @Test
    public void injectsConstructorParametersRecursively() throws NoSuchMethodException
    {
        Service service = Injector.create(Service.class);

        /* The dependency reached by both paths is shared. */
        assertThat(service.intermediate.dependency).isSameAs(service.dependency);
        assertThat(Injector.create(Dependency.class)).isSameAs(service.dependency);
        assertThat(Injector.create(Intermediate.class)).isSameAs(service.intermediate);
    }

    /* Repeated requests reuse an instance until the cache is reset. */
    @Test
    public void cachesInstancesUntilReset() throws NoSuchMethodException
    {
        Dependency dependency = Injector.create(Dependency.class);
        assertThat(Injector.create(Dependency.class)).isSameAs(dependency);
        Injector.resetForTesting();
        assertThat(Injector.create(Dependency.class)).isNotSameAs(dependency);
    }

    /* An interface binding shares the implementation's cache and allows a test override. */
    @Test
    public void resolvesInterfaceThroughItsImplementation()
    {
        Injector.bindImplementation(ServiceContract.class, Service.class);
        ServiceContract service = Injector.create(ServiceContract.class);
        assertThat(service).isSameAs(Injector.create(Service.class));
        assertThat(Injector.createFresh(ServiceContract.class)).isNotSameAs(service);

        /* Override the interface without replacing the cached implementation. */
        ServiceContract replacement = Injector.createFresh(Service.class);
        Injector.bindInstance(ServiceContract.class, replacement);
        assertThat(Injector.create(ServiceContract.class)).isSameAs(replacement);
        assertThat(Injector.create(Service.class)).isSameAs(service);
    }

    /* A public no-argument constructor can be used without an annotation. */
    @Test
    public void fallsBackToNoArgumentConstructor() throws NoSuchMethodException
    {
        assertThat(Injector.create(Unannotated.class)).isNotNull();
    }

    /* An unannotated constructor with parameters is ineligible. */
    @Test
    public void rejectsUnannotatedConstructorWithParameters()
    {
        assertThatThrownBy(() -> Injector.create(RequiresAnnotation.class))
                .isInstanceOf(RuntimeException.class)
                .hasCauseInstanceOf(NoSuchMethodException.class);
    }

    /* Report constructor failures with their original cause. */
    @Test
    public void preservesConstructorFailure()
    {
        assertThatThrownBy(() -> Injector.create(Failing.class))
                .isInstanceOf(RuntimeException.class)
                .cause()
                .isInstanceOf(InvocationTargetException.class)
                .cause()
                .isSameAs(Failing.FAILURE);
    }

    /* Supply an interface for testing constructor bindings. */
    public interface ServiceContract
    {
    }

    /* Hold a lazy reference to a type that has a direct dependency on this one. */
    public static class LazyFirst
    {
        final Provider<LazySecond> second;

        @Inject
        public LazyFirst(Provider<LazySecond> second)
        {
            this.second = second;
        }
    }

    /* Require the original instance when this dependency is finally created. */
    public static class LazySecond
    {
        final LazyFirst first;

        @Inject
        public LazySecond(LazyFirst first)
        {
            this.first = first;
        }
    }

    /* Force the provider before the injector has cached its target. */
    public static class EagerProvider
    {
        @Inject
        public EagerProvider(Provider<EagerProvider> self)
        {
            self.get();
        }
    }

    /* Supply a shared dependency with no constructor parameters. */
    public static class Dependency
    {
        @Inject
        public Dependency()
        {
        }
    }

    /* Add an indirect path to the shared dependency. */
    public static class Intermediate
    {
        final Dependency dependency;

        @Inject
        public Intermediate(Dependency dependency)
        {
            this.dependency = dependency;
        }
    }

    /* Request two constructor arguments and provide an unannotated alternative. */
    public static class Service implements ServiceContract
    {
        final Dependency dependency;
        final Intermediate intermediate;

        public Service()
        {
            throw new AssertionError("Unannotated constructor was called");
        }

        @Inject
        public Service(Dependency dependency, Intermediate intermediate)
        {
            this.dependency = dependency;
            this.intermediate = intermediate;
        }
    }

    /* Provide a type with an implicit public no-argument constructor. */
    public static class Unannotated
    {
    }

    /* Request the same type directly. */
    public static class SelfDependent
    {
        @Inject
        public SelfDependent(SelfDependent dependency)
        {
        }
    }

    /* Request the same type indirectly through another constructor. */
    public static class First
    {
        @Inject
        public First(Second dependency)
        {
        }
    }

    public static class Second
    {
        @Inject
        public Second(First dependency)
        {
        }
    }

    /* Provide a type with neither an annotated nor a public no-argument constructor. */
    public static class RequiresAnnotation
    {
        public RequiresAnnotation(Dependency dependency)
        {
        }
    }

    /* Throw a recognisable exception from an injectable constructor. */
    public static class Failing
    {
        static final IllegalStateException FAILURE = new IllegalStateException("Constructor failed");

        @Inject
        public Failing()
        {
            throw FAILURE;
        }
    }
}
