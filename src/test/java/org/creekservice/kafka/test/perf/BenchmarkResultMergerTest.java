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

import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.creekservice.kafka.test.perf.performance.util.JsonToMarkdownConvertor;
import org.creekservice.kafka.test.perf.performance.util.PerformanceDataValidator;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class BenchmarkResultMergerTest {

    private static final String BENCHMARK = "JsonValidateBenchmark";

    @TempDir private Path includesRoot;

    private BenchmarkResultMerger merger;

    @BeforeEach
    void setUp() {
        merger =
                new BenchmarkResultMerger(
                        includesRoot,
                        new PerformanceDataValidator(),
                        new JsonToMarkdownConvertor());
    }

    @Test
    void shouldThrowIfNoFragmentsFound() {
        // When:
        final Exception e =
                assertThrows(IllegalStateException.class, () -> merger.merge(BENCHMARK));

        // Then:
        assertThat(
                e.getMessage(),
                is("No result fragments found for " + BENCHMARK + " under " + includesRoot));
    }

    @Test
    void shouldMergeSingleFragment() throws Exception {
        // Given:
        writeFragment("Medeia", fragment(result("Medeia")));

        // When:
        merger.merge(BENCHMARK);

        // Then:
        final String merged = readMergedJson();
        assertThat(merged, containsString("measureDraft_07_Medeia"));
        assertThat(readMergedMarkdown(), containsString("measureDraft_07_Medeia"));
    }

    @Test
    void shouldMergeMultipleFragments() throws Exception {
        // Given:
        writeFragment("Medeia", fragment(result("Medeia")));
        writeFragment("Vertx", fragment(result("Vertx")));

        // When:
        merger.merge(BENCHMARK);

        // Then:
        final String merged = readMergedJson();
        assertThat(merged, containsString("measureDraft_07_Medeia"));
        assertThat(merged, containsString("measureDraft_07_Vertx"));

        final String markdown = readMergedMarkdown();
        assertThat(markdown, containsString("measureDraft_07_Medeia"));
        assertThat(markdown, containsString("measureDraft_07_Vertx"));
    }

    @Test
    void shouldSkipEmptyFragments() throws Exception {
        // Given:
        writeFragment("Jackson", "[]");
        writeFragment("Medeia", fragment(result("Medeia")));

        // When:
        merger.merge(BENCHMARK);

        // Then:
        final String merged = readMergedJson();
        assertThat(merged, containsString("measureDraft_07_Medeia"));
    }

    @Test
    void shouldOnlyMergeFragmentsForTheRequestedBenchmark() throws Exception {
        // Given:
        writeFragment(includesRoot.resolve("JsonSerdeBenchmark_Medeia.json"), "[]");
        writeFragment("Medeia", fragment(result("Medeia")));

        // When:
        merger.merge(BENCHMARK);

        // Then: did not throw, and merged file only contains the validate benchmark results.
        assertThat(readMergedJson(), containsString("measureDraft_07_Medeia"));
    }

    @Test
    void shouldPropagateValidationFailures() throws Exception {
        // Given:
        writeFragment("Medeia", fragment(result("InvalidImpl")));

        // When:
        final Exception e =
                assertThrows(IllegalArgumentException.class, () -> merger.merge(BENCHMARK));

        // Then:
        assertThat(e.getMessage(), containsString("InvalidImpl"));
    }

    private void writeFragment(final String implShortName, final String json) throws IOException {
        writeFragment(includesRoot.resolve(BENCHMARK + "_" + implShortName + ".json"), json);
    }

    private void writeFragment(final Path path, final String json) throws IOException {
        Files.write(path, json.getBytes(StandardCharsets.UTF_8));
    }

    private static String result(final String implShortName) {
        return "{"
                + "\"benchmark\" : \"org.creekservice.kafka.test.perf.performance."
                + BENCHMARK
                + ".measureDraft_07_"
                + implShortName
                + "\","
                + "\"mode\" : \"avgt\","
                + "\"primaryMetric\" : {"
                + "\"score\" : 0.34276444437738995,"
                + "\"scoreError\" : 0.0038394222791281593,"
                + "\"scoreUnit\" : \"ms/op\""
                + "}"
                + "}";
    }

    private static String fragment(final String... results) {
        return "[" + String.join(",", results) + "]";
    }

    private String readMergedJson() throws IOException {
        return Files.readString(includesRoot.resolve(BENCHMARK + ".json"), StandardCharsets.UTF_8);
    }

    private String readMergedMarkdown() throws IOException {
        return Files.readString(includesRoot.resolve(BENCHMARK + ".md"), StandardCharsets.UTF_8);
    }
}
