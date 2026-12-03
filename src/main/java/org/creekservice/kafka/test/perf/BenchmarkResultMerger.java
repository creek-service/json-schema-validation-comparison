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

import static java.util.Objects.requireNonNull;
import static org.creekservice.kafka.test.perf.ProjectPaths.INCLUDES_ROOT;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.json.JsonMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.Stream;
import org.creekservice.kafka.test.perf.performance.util.JsonToMarkdownConvertor;
import org.creekservice.kafka.test.perf.performance.util.PerformanceDataValidator;

/**
 * Merges the per-implementation JSON result fragments, produced by running a single
 * implementation's benchmarks, back into a single JSON file, matching the output of running all
 * implementations' benchmarks in a single process.
 */
public final class BenchmarkResultMerger {

    private final Path includesRoot;
    private final PerformanceDataValidator validator;
    private final JsonToMarkdownConvertor convertor;
    private final ObjectMapper mapper;

    public static void main(final String[] args) {
        if (args.length != 1) {
            throw new IllegalArgumentException(
                    "Invoke with exactly one argument: the benchmark class name whose result"
                            + " fragments should be merged, e.g. JsonValidateBenchmark");
        }

        new BenchmarkResultMerger().merge(args[0]);
    }

    public BenchmarkResultMerger() {
        this(INCLUDES_ROOT, new PerformanceDataValidator(), new JsonToMarkdownConvertor());
    }

    BenchmarkResultMerger(
            final Path includesRoot,
            final PerformanceDataValidator validator,
            final JsonToMarkdownConvertor convertor) {
        this.includesRoot = requireNonNull(includesRoot, "includesRoot");
        this.validator = requireNonNull(validator, "validator");
        this.convertor = requireNonNull(convertor, "convertor");
        this.mapper =
                JsonMapper.builder()
                        .build(); // Todo: Configure to read numbers using big decimal to avoid loss
        // of precision?
    }

    /**
     * Merge the per-implementation JSON result fragments for the supplied {@code benchmark} into a
     * single JSON file, and then validate the merged result and convert it to markdown.
     *
     * @param benchmark the benchmark class name whose result fragments should be merged, e.g.
     *     {@code JsonValidateBenchmark}.
     */
    public void merge(final String benchmark) {
        final List<Path> fragments = findFragments(benchmark);

        final ArrayNode merged = mapper.createArrayNode();
        for (final Path fragment : fragments) {
            merged.addAll(readFragment(fragment));
        }

        final Path mergedFile = includesRoot.resolve(benchmark + ".json");
        writeJson(merged, mergedFile);

        validator.validate(mergedFile);
        convertor.convert(mergedFile, includesRoot);
    }

    private List<Path> findFragments(final String benchmark) {
        final String prefix = benchmark + "_";
        try (Stream<Path> files = Files.list(includesRoot)) {
            final List<Path> fragments =
                    files.filter(path -> isFragment(path, prefix)).sorted().toList();
            if (fragments.isEmpty()) {
                throw new IllegalStateException(
                        "No result fragments found for " + benchmark + " under " + includesRoot);
            }
            return fragments;
        } catch (IOException e) {
            throw new RuntimeException("Failed to list " + includesRoot, e);
        }
    }

    private static boolean isFragment(final Path path, final String prefix) {
        final String fileName = requireNonNull(path.getFileName(), "fileName").toString();
        return fileName.startsWith(prefix) && fileName.endsWith(".json");
    }

    private ArrayNode readFragment(final Path fragment) {
        final JsonNode node = readJson(fragment);
        if (!node.isArray()) {
            throw new IllegalStateException(
                    "Expected a JSON array in result fragment: " + fragment);
        }
        return (ArrayNode) node;
    }

    private JsonNode readJson(final Path path) {
        try {
            return mapper.readTree(path.toFile());
        } catch (IOException e) {
            throw new RuntimeException("Failed to read " + path, e);
        }
    }

    private void writeJson(final ArrayNode merged, final Path mergedFile) {
        try {
            mapper.writerWithDefaultPrettyPrinter().writeValue(mergedFile.toFile(), merged);
        } catch (IOException e) {
            throw new RuntimeException("Failed to write to " + mergedFile, e);
        }
    }
}
