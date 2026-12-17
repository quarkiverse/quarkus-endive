package io.quarkiverse.endive.test.wasm;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import io.quarkiverse.endive.runtime.WasmQuarkusConfig;
import io.quarkiverse.endive.runtime.wasm.ExecutionMode;
import io.quarkiverse.endive.runtime.wasm.WasmQuarkusContext;
import io.quarkiverse.endive.runtime.wasm.WasmQuarkusContextRecorder;
import io.quarkus.runtime.LaunchMode;
import io.quarkus.runtime.RuntimeValue;
import run.endive.compiler.InterpreterFallback;
import run.endive.runtime.Instance;
import run.endive.runtime.Machine;

class WasmQuarkusContextRecorderTest {

    private final WasmQuarkusContextRecorder recorder = new WasmQuarkusContextRecorder();

    private LaunchMode previousLaunchMode;

    @BeforeEach
    void pinProdLaunchMode() {
        // getMachineFactory() branches on LaunchMode.current(), a JVM-global static set by whichever Quarkus test
        // ran last in this fork; pin it to NORMAL so this test exercises the PROD/NATIVE path deterministically.
        previousLaunchMode = LaunchMode.current();
        LaunchMode.set(LaunchMode.NORMAL);
    }

    @AfterEach
    void restoreLaunchMode() {
        LaunchMode.set(previousLaunchMode);
    }

    @Test
    void staticModuleUsesTheResolvedGeneratedMachineFactory() {
        final Machine machine = (funcId, args) -> args;
        final RuntimeValue<Function<Instance, Machine>> machineFactory = new RuntimeValue<>(instance -> machine);
        final WasmQuarkusConfig config = configWithModule("static-module", moduleConfig("foo.Bar", "module.wasm", null));

        final WasmQuarkusContext context = (WasmQuarkusContext) recorder
                .createContext("static-module", config, false, "/base", machineFactory)
                .getValue();

        assertEquals(machine, context.getMachineFactory().apply(null));
    }

    @Test
    void dynamicModuleIsNotGivenAGeneratedMachineFactory() {
        // a null RuntimeValue is what the deployment processor passes for dynamically loaded modules
        final WasmQuarkusConfig config = configWithModule("dynamic-module", moduleConfig("foo.Baz", null, null));

        final WasmQuarkusContext context = (WasmQuarkusContext) recorder
                .createContext("dynamic-module", config, false, "/base", null)
                .getValue();

        // falls back to the configured execution mode instead of a (never requested) generated factory
        assertNotNull(context.getMachineFactory());
    }

    private static WasmQuarkusConfig configWithModule(final String key, final WasmQuarkusConfig.ModuleConfig moduleConfig) {
        return () -> Map.of(key, moduleConfig);
    }

    private static WasmQuarkusConfig.ModuleConfig moduleConfig(final String name, final String wasmFile,
            final String wasmResource) {
        return new WasmQuarkusConfig.ModuleConfig() {
            @Override
            public Optional<String> wasmFile() {
                return Optional.ofNullable(wasmFile);
            }

            @Override
            public Optional<String> wasmResource() {
                return Optional.ofNullable(wasmResource);
            }

            @Override
            public String name() {
                return name;
            }

            @Override
            public CompilerConfig compiler() {
                return new CompilerConfig() {
                    @Override
                    public ExecutionMode executionMode() {
                        return ExecutionMode.RuntimeCompiler;
                    }

                    @Override
                    public InterpreterFallback interpreterFallback() {
                        return InterpreterFallback.WARN;
                    }

                    @Override
                    public Optional<List<Integer>> interpretedFunctions() {
                        return Optional.empty();
                    }
                };
            }
        };
    }
}
