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
import static org.hamcrest.MatcherAssert.assertThat;
import static org.hamcrest.Matchers.is;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.List;
import java.util.regex.Pattern;
import org.junit.jupiter.api.Test;
import org.junitpioneer.jupiter.ClearSystemProperty;
import org.junitpioneer.jupiter.SetSystemProperty;

class PerformanceMainTest {

    @Test
    @ClearSystemProperty(key = PerformanceMain.IMPL_FILTER_PROPERTY)
    void shouldDefaultImplFilterToMatchEverythingWhenPropertyNotSet() {
        assertThat(PerformanceMain.implFilter(), is(PerformanceMain.DEFAULT_IMPL_FILTER));
    }

    @Test
    @SetSystemProperty(key = PerformanceMain.IMPL_FILTER_PROPERTY, value = "  ")
    void shouldTreatBlankImplFilterAsNotSet() {
        assertThat(PerformanceMain.implFilter(), is(PerformanceMain.DEFAULT_IMPL_FILTER));
    }

    @Test
    @SetSystemProperty(key = PerformanceMain.IMPL_FILTER_PROPERTY, value = "Medeia")
    void shouldReturnImplFilterWhenSet() {
        assertThat(PerformanceMain.implFilter(), is("Medeia"));
    }

    @Test
    @ClearSystemProperty(key = PerformanceMain.POST_PROCESS_PROPERTY)
    void shouldDefaultPostProcessToTrueWhenPropertyNotSet() {
        assertThat(PerformanceMain.postProcess(), is(true));
    }

    @Test
    @SetSystemProperty(key = PerformanceMain.POST_PROCESS_PROPERTY, value = "false")
    void shouldReturnPostProcessWhenSetFalse() {
        assertThat(PerformanceMain.postProcess(), is(false));
    }

    @Test
    @SetSystemProperty(key = PerformanceMain.POST_PROCESS_PROPERTY, value = "true")
    void shouldReturnPostProcessWhenSetTrue() {
        assertThat(PerformanceMain.postProcess(), is(true));
    }

    @Test
    void shouldBuildResultFileWithoutSuffixWhenPostProcessing() {
        assertThat(
                PerformanceMain.resultFile("JsonValidateBenchmark", "Medeia", true),
                is(INCLUDES_ROOT.resolve("JsonValidateBenchmark.json")));
    }

    @Test
    void shouldBuildResultFileWithFilterSuffixWhenNotPostProcessing() {
        assertThat(
                PerformanceMain.resultFile("JsonValidateBenchmark", "Medeia", false),
                is(INCLUDES_ROOT.resolve("JsonValidateBenchmark_Medeia.json")));
    }

    @Test
    void shouldBuildAnchoredIncludeRegex() {
        assertThat(
                PerformanceMain.includeRegex("JsonValidateBenchmark", "Medeia"),
                is("JsonValidateBenchmark\\.measure.*_Medeia$"));
    }

    @Test
    void shouldAnchorIncludeRegexToAvoidPartialNameMatches() {
        // Given:
        final Pattern pattern =
                Pattern.compile(PerformanceMain.includeRegex("JsonValidateBenchmark", "Sjf4j"));

        // Then:
        assertThat(pattern.matcher("JsonValidateBenchmark.measureDraft_07_Sjf4j").find(), is(true));
        assertThat(
                pattern.matcher("JsonValidateBenchmark.measureDraft_07_Sjf4jCompiled").find(),
                is(false));
    }

    @Test
    void shouldMatchEveryImplementationWithDefaultFilter() {
        // Given:
        final Pattern pattern =
                Pattern.compile(
                        PerformanceMain.includeRegex(
                                "JsonValidateBenchmark", PerformanceMain.DEFAULT_IMPL_FILTER));

        // Then:
        assertThat(
                pattern.matcher("JsonValidateBenchmark.measureDraft_07_Medeia").find(), is(true));
        assertThat(
                pattern.matcher("JsonValidateBenchmark.measureDraft_2020_12_Sjf4jCompiled").find(),
                is(true));
    }

    @Test
    void shouldFilterArgsForImpl() {
        // Given:
        final List<String> args = List.of("-wi", "0", "JsonValidateBenchmark", "-i", "1");

        // When:
        final List<String> filtered =
                PerformanceMain.filterArgsForImpl(args, "JsonValidateBenchmark", "Medeia");

        // Then:
        assertThat(
                filtered,
                is(List.of("-wi", "0", "JsonValidateBenchmark\\.measure.*_Medeia$", "-i", "1")));
    }

    @Test
    void shouldThrowIfBenchmarkArgMissingWhenFiltering() {
        // Given:
        final List<String> args = List.of("-wi", "0");

        // When:
        final Exception e =
                assertThrows(
                        IllegalStateException.class,
                        () ->
                                PerformanceMain.filterArgsForImpl(
                                        args, "JsonValidateBenchmark", "Medeia"));

        // Then:
        assertThat(
                e.getMessage(),
                is("Could not find benchmark include argument 'JsonValidateBenchmark' to filter."));
    }

    @Test
    void shouldFindMatchingBenchmarksForKnownImplementation() {
        assertThat(
                PerformanceMain.hasMatchingBenchmarks("JsonValidateBenchmark", "Medeia"), is(true));
    }

    @Test
    void shouldFindMatchingBenchmarksWithDefaultFilter() {
        assertThat(
                PerformanceMain.hasMatchingBenchmarks(
                        "JsonValidateBenchmark", PerformanceMain.DEFAULT_IMPL_FILTER),
                is(true));
    }

    @Test
    void shouldFindNoMatchingBenchmarksForImplementationNotUnderValidateBenchmark() {
        // Jackson only has JsonSerdeBenchmark benchmarks, not JsonValidateBenchmark ones.
        assertThat(
                PerformanceMain.hasMatchingBenchmarks("JsonValidateBenchmark", "Jackson"),
                is(false));
    }

    @Test
    void shouldThrowOnUnknownBenchmarkClass() {
        final Exception e =
                assertThrows(
                        IllegalArgumentException.class,
                        () -> PerformanceMain.hasMatchingBenchmarks("NotABenchmark", "Medeia"));

        assertThat(e.getMessage(), is("Unknown benchmark class: NotABenchmark"));
    }

    @Test
    void shouldNotThrowWhenRequiringMatchingBenchmarksThatExist() {
        PerformanceMain.requireMatchingBenchmarks("JsonValidateBenchmark", "Medeia");

        // Then: did not throw.
    }

    @Test
    void shouldHardFailWhenRequiringMatchingBenchmarksThatDoNotExist() {
        // When:
        final Exception e =
                assertThrows(
                        IllegalStateException.class,
                        () ->
                                PerformanceMain.requireMatchingBenchmarks(
                                        "JsonValidateBenchmark", "Jackson"));

        // Then:
        assertThat(
                e.getMessage(),
                is(
                        "No benchmark methods found matching filter 'Jackson' in benchmark class"
                                + " 'JsonValidateBenchmark'. If this implementation is deliberately"
                                + " not benchmarked here, exclude it from this benchmark's CI"
                                + " matrix instead of relying on this check."));
    }
}
