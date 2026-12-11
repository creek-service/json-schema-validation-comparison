/*
 * Copyright 2023-2025 Creek Contributors (https://github.com/creek-service)
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package org.creekservice.kafka.test.perf;

import static org.creekservice.kafka.test.perf.ProjectPaths.INCLUDES_ROOT;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;
import org.creekservice.kafka.test.perf.performance.util.JsonToMarkdownConvertor;
import org.creekservice.kafka.test.perf.performance.util.PerformanceDataValidator;
import org.openjdk.jmh.annotations.Benchmark;
import org.openjdk.jmh.runner.options.CommandLineOptionException;
import org.openjdk.jmh.runner.options.CommandLineOptions;

/** Entry point for running the performance benchmarks. */
public final class PerformanceMain {

    private static final String PERFORMANCE_PACKAGE =
            "org.creekservice.kafka.test.perf.performance.";

    /** System property used to limit a benchmark run to a single implementation. */
    static final String IMPL_FILTER_PROPERTY = "implFilter";

    /** Matches every implementation: the default when {@link #IMPL_FILTER_PROPERTY} is unset. */
    static final String DEFAULT_IMPL_FILTER = ".*";

    /**
     * System property controlling whether this run validates its JSON output and converts it to
     * Markdown, i.e. whether this is a final, self-contained result, or a fragment that will later
     * be combined with others by {@link BenchmarkResultMerger}.
     */
    static final String POST_PROCESS_PROPERTY = "postProcess";

    private PerformanceMain() {}

    public static void main(final String[] suppliedArgs) throws Exception {
        final List<String> args = List.of(suppliedArgs);

        final String benchmark = extractBenchmark(args);
        final String implFilter = implFilter();
        final boolean postProcess = postProcess();

        ensureOutputDirectory();

        final Path jsonResultFile = resultFile(benchmark, implFilter, postProcess);

        requireMatchingBenchmarks(benchmark, implFilter);

        final List<String> filteredArgs = filterArgsForImpl(args, benchmark, implFilter);

        runBenchmarks(filteredArgs, jsonResultFile);

        if (!Files.exists(jsonResultFile)) {
            throw new IllegalStateException(
                    "JMH did not produce the expected output file: " + jsonResultFile);
        }

        if (postProcess) {
            validateJsonOutput(jsonResultFile);
            writeMarkdownOutput(jsonResultFile);
        }
    }

    static String implFilter() {
        return Optional.ofNullable(System.getProperty(IMPL_FILTER_PROPERTY))
                .map(String::trim)
                .filter(filter -> !filter.isEmpty())
                .orElse(DEFAULT_IMPL_FILTER);
    }

    static boolean postProcess() {
        return Optional.ofNullable(System.getProperty(POST_PROCESS_PROPERTY))
                .map(String::trim)
                .filter(value -> !value.isEmpty())
                .map(Boolean::parseBoolean)
                .orElse(true);
    }

    static Path resultFile(
            final String benchmark, final String implFilter, final boolean postProcess) {
        final String suffix = postProcess ? "" : "_" + implFilter;
        return INCLUDES_ROOT.resolve(benchmark + suffix + ".json");
    }

    static String includeRegex(final String benchmark, final String implFilter) {
        return benchmark + "\\.measure.*_" + implFilter + "$";
    }

    static List<String> filterArgsForImpl(
            final List<String> suppliedArgs, final String benchmark, final String implFilter) {
        final int index = suppliedArgs.indexOf(benchmark);
        if (index < 0) {
            throw new IllegalStateException(
                    "Could not find benchmark include argument '" + benchmark + "' to filter.");
        }

        final List<String> result = new ArrayList<>(suppliedArgs);
        result.set(index, includeRegex(benchmark, implFilter));
        return result;
    }

    static boolean hasMatchingBenchmarks(final String benchmark, final String implFilter) {
        final Pattern pattern = Pattern.compile(includeRegex(benchmark, implFilter));
        final Class<?> benchmarkClass;
        try {
            benchmarkClass = Class.forName(PERFORMANCE_PACKAGE + benchmark);
        } catch (ClassNotFoundException e) {
            throw new IllegalArgumentException("Unknown benchmark class: " + benchmark, e);
        }

        return Arrays.stream(benchmarkClass.getDeclaredMethods())
                .filter(method -> method.isAnnotationPresent(Benchmark.class))
                .anyMatch(method -> pattern.matcher(benchmark + "." + method.getName()).find());
    }

    static void requireMatchingBenchmarks(final String benchmark, final String implFilter) {
        if (!hasMatchingBenchmarks(benchmark, implFilter)) {
            throw new IllegalStateException(
                    "No benchmark methods found matching filter '"
                            + implFilter
                            + "' in benchmark class '"
                            + benchmark
                            + "'. If this implementation is deliberately not benchmarked here,"
                            + " exclude it from this benchmark's CI matrix instead of relying on"
                            + " this check.");
        }
    }

    private static String extractBenchmark(final List<String> args) {
        try {
            final CommandLineOptions cmdOptions =
                    new CommandLineOptions(args.toArray(new String[0]));
            final List<String> benchmarks = cmdOptions.getIncludes();
            if (benchmarks.size() != 1) {
                throw new CommandLineOptionException(
                        "A single benchmark to run must be supplied. Got: " + benchmarks);
            }

            return benchmarks.get(0);
        } catch (CommandLineOptionException e) {
            System.err.println("Error parsing command line:");
            System.err.println(" " + e.getMessage());
            System.exit(1);
            return null;
        }
    }

    private static void ensureOutputDirectory() throws IOException {
        Files.createDirectories(INCLUDES_ROOT);
    }

    private static void runBenchmarks(final List<String> suppliedArgs, final Path jsonResultFile)
            throws IOException {
        final List<String> additionalArgs =
                List.of(
                        // Output results in csv format
                        "-rf",
                        "json",
                        // To a named file
                        "-rff",
                        jsonResultFile.toString(),
                        // Fail on Error
                        "-foe",
                        "true");

        final List<String> allArgs = new ArrayList<>(additionalArgs);
        allArgs.addAll(suppliedArgs);

        org.openjdk.jmh.Main.main(allArgs.toArray(new String[0]));
    }

    private static void validateJsonOutput(final Path jsonResultFile) {
        new PerformanceDataValidator().validate(jsonResultFile);
    }

    private static void writeMarkdownOutput(final Path jsonResultFile) {
        new JsonToMarkdownConvertor().convert(jsonResultFile, INCLUDES_ROOT);
    }
}
