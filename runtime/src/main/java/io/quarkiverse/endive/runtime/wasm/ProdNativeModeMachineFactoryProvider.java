package io.quarkiverse.endive.runtime.wasm;

import java.util.Objects;
import java.util.function.Function;
import java.util.function.Supplier;

import io.quarkus.logging.Log;
import run.endive.compiler.MachineFactoryCompiler;
import run.endive.runtime.Instance;
import run.endive.runtime.InterpreterMachine;
import run.endive.runtime.Machine;

/**
 * Discriminates between statically configured vs. dynamically loaded payload in PROD/RUN/NATIVE mode.
 */
public class ProdNativeModeMachineFactoryProvider implements Supplier<Function<Instance, Machine>> {
    private static final String MACHINE_FACTORY_SUFFIX = "MachineFactory";

    private final boolean isDynamic;
    private final Function<Instance, Machine> generatedMachineFactory;
    private final ExecutionMode executionMode;

    public ProdNativeModeMachineFactoryProvider(final boolean isDynamic,
            final Function<Instance, Machine> generatedMachineFactory, final ExecutionMode executionMode) {
        this.isDynamic = isDynamic;
        this.generatedMachineFactory = generatedMachineFactory;
        this.executionMode = executionMode;
    }

    @Override
    public Function<Instance, Machine> get() {
        if (!isDynamic) {
            // PROD/NATIVE mode + Static Wasm payload means a Java API is generated at build time, and SHOULD
            // definitely be used - let's override the execution mode
            Log.info("  PROD/NATIVE mode enabled + static Wasm payload, build-time compiler will be used");
            final Function<Instance, Machine> factory = Objects.requireNonNull(generatedMachineFactory,
                    "The build-time generated machine factory is missing");
            // the generated factory class is named "<module name>MachineFactory", recover the module name from it
            // for diagnostics rather than threading it through as a separate argument
            final String factoryClassName = factory.getClass().getName();
            final String moduleName = factoryClassName.endsWith(MACHINE_FACTORY_SUFFIX)
                    ? factoryClassName.substring(0, factoryClassName.length() - MACHINE_FACTORY_SUFFIX.length())
                    : factoryClassName;
            return instance -> {
                try {
                    return factory.apply(instance);
                } catch (RuntimeException | LinkageError e) {
                    throw new IllegalStateException(
                            "Failed to instantiate the build-time generated machine for Wasm module '" + moduleName
                                    + "'. Expected a public '" + moduleName + "Machine(Instance)' constructor to be "
                                    + "present in the generated class.",
                            e);
                }
            };
        } else {
            // PROD/NATIVE mode + Dynamic Wasm payload, generated Java API does not exist, use the
            // configured execution mode
            if (Objects.requireNonNull(executionMode) == ExecutionMode.RuntimeCompiler) {
                Log.info("  PROD/NATIVE mode enabled + dynamic Wasm payload, runtime compiler will be used");
                return MachineFactoryCompiler::compile;
            } else {
                Log.warn("  PROD/NATIVE mode enabled + dynamic Wasm payload, interpreter will be used");
                return InterpreterMachine::new;
            }
        }
    }
}
