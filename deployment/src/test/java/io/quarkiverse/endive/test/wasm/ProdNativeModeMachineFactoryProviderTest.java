package io.quarkiverse.endive.test.wasm;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.function.Function;

import org.junit.jupiter.api.Test;

import io.quarkiverse.endive.runtime.wasm.ExecutionMode;
import io.quarkiverse.endive.runtime.wasm.ProdNativeModeMachineFactoryProvider;
import run.endive.runtime.Instance;
import run.endive.runtime.Machine;

class ProdNativeModeMachineFactoryProviderTest {

    @Test
    void staticModuleUsesTheGeneratedMachineFactory() {
        final Machine expected = (funcId, args) -> args;
        final Function<Instance, Machine> generatedMachineFactory = new FooBarMachineFactory(expected);

        final Function<Instance, Machine> factory = new ProdNativeModeMachineFactoryProvider(false,
                generatedMachineFactory, ExecutionMode.RuntimeCompiler).get();

        assertEquals(expected, factory.apply(null));
    }

    @Test
    void staticModuleWithoutAGeneratedMachineFactoryFailsFast() {
        assertThrows(NullPointerException.class,
                () -> new ProdNativeModeMachineFactoryProvider(false, null, ExecutionMode.RuntimeCompiler).get());
    }

    @Test
    void staticModuleWrapsGeneratedMachineFactoryFailuresWithModuleContextDerivedFromTheFactoryClassName() {
        final Function<Instance, Machine> generatedMachineFactory = new ThrowingBazMachineFactory();

        final Function<Instance, Machine> factory = new ProdNativeModeMachineFactoryProvider(false,
                generatedMachineFactory, ExecutionMode.RuntimeCompiler).get();

        final IllegalStateException exception = assertThrows(IllegalStateException.class, () -> factory.apply(null));
        // the module name is recovered from the generated factory's class name (stripping the "MachineFactory" suffix),
        // rather than being passed in as a separate constructor argument
        assertTrue(exception.getMessage().contains("ThrowingBaz"), exception.getMessage());
        assertNotNull(exception.getCause());
    }

    @Test
    void dynamicModuleIgnoresTheGeneratedMachineFactory() {
        final Function<Instance, Machine> factory = new ProdNativeModeMachineFactoryProvider(true, null,
                ExecutionMode.RuntimeCompiler).get();

        assertNotNull(factory);
    }

    /**
     * Mimics the naming convention ({@code <module name>MachineFactory}) of the Gizmo-generated factory classes.
     */
    private static class FooBarMachineFactory implements Function<Instance, Machine> {
        private final Machine machine;

        FooBarMachineFactory(final Machine machine) {
            this.machine = machine;
        }

        @Override
        public Machine apply(final Instance instance) {
            return machine;
        }
    }

    /**
     * Mimics a Gizmo-generated factory whose target {@code <module name>Machine} constructor is missing/mismatched.
     */
    private static class ThrowingBazMachineFactory implements Function<Instance, Machine> {
        @Override
        public Machine apply(final Instance instance) {
            throw new NoSuchMethodError("ThrowingBazMachine.<init>(Instance)");
        }
    }
}
