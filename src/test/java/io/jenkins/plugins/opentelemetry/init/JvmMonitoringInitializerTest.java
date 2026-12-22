/*
 * Copyright The Original Author or Authors
 * SPDX-License-Identifier: Apache-2.0
 */

package io.jenkins.plugins.opentelemetry.init;

import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.abort;

import com.sun.management.OperatingSystemMXBean;
import io.opentelemetry.instrumentation.runtimemetrics.java17.RuntimeMetrics;
import io.opentelemetry.sdk.OpenTelemetrySdk;
import io.opentelemetry.sdk.metrics.SdkMeterProvider;
import io.opentelemetry.sdk.metrics.data.MetricData;
import io.opentelemetry.sdk.testing.exporter.InMemoryMetricReader;
import java.lang.management.ManagementFactory;
import java.time.Duration;
import java.util.Collection;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.stream.Collectors;
import org.awaitility.core.ConditionTimeoutException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Each JVM metric must be exported by a single instrumentation scope, see
 * <a href="https://github.com/jenkinsci/opentelemetry-plugin/issues/1320">#1320</a>.
 */
class JvmMonitoringInitializerTest {

    private InMemoryMetricReader metricReader;
    private OpenTelemetrySdk openTelemetry;
    private RuntimeMetrics runtimeMetrics;

    @BeforeEach
    void setUp() {
        metricReader = InMemoryMetricReader.create();
        openTelemetry = OpenTelemetrySdk.builder()
                .setMeterProvider(SdkMeterProvider.builder()
                        .registerMetricReader(metricReader)
                        .build())
                .build();
        runtimeMetrics = JvmMonitoringInitializer.buildRuntimeMetrics(openTelemetry);
    }

    @AfterEach
    void tearDown() {
        runtimeMetrics.close();
        openTelemetry.close();
    }

    @Test
    void jvmMetricsAreNotExportedByTwoScopes() {
        // Trigger GC and give JFR time to stream its events, so JFR-based metrics would show up if enabled
        System.gc();
        await().pollDelay(Duration.ofSeconds(2))
                .atMost(Duration.ofSeconds(20))
                .until(() -> metricNames(metricReader.collectAllMetrics()).contains("jvm.memory.used"));

        Map<String, Set<String>> scopesByMetric = new TreeMap<>();
        for (MetricData metric : metricReader.collectAllMetrics()) {
            scopesByMetric
                    .computeIfAbsent(metric.getName(), name -> new TreeSet<>())
                    .add(metric.getInstrumentationScopeInfo().getName());
        }
        Map<String, Set<String>> duplicates = scopesByMetric.entrySet().stream()
                .filter(entry -> entry.getValue().size() > 1)
                .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));

        assertEquals(Map.of(), duplicates, "JVM metrics exported by more than one scope");
    }

    @Test
    void jvmMetricsPreviouslyCollectedWithJfrAreStillExported() {
        // jvm.gc.duration is left out: it is only recorded once a GC notification has been received
        assertExported(Set.of("jvm.buffer.memory.used", "jvm.class.loaded", "jvm.memory.used", "jvm.thread.count"));
    }

    @Test
    void cpuUtilizationMetricsPreviouslyCollectedWithJfrAreStillExported() {
        // The metrics are only exported when the JVM can read the CPU load, which is not the case on every Windows host
        OperatingSystemMXBean os = ManagementFactory.getPlatformMXBean(OperatingSystemMXBean.class);
        try {
            await().atMost(Duration.ofSeconds(10)).until(() -> os.getCpuLoad() >= 0 && os.getProcessCpuLoad() >= 0);
        } catch (ConditionTimeoutException e) {
            abort("The JVM does not report the CPU load on this host");
        }

        assertExported(Set.of("jvm.cpu.recent_utilization", "jvm.system.cpu.utilization"));
    }

    private void assertExported(Set<String> expected) {
        await().atMost(Duration.ofSeconds(20)).untilAsserted(() -> {
            Set<String> names = metricNames(metricReader.collectAllMetrics());
            assertTrue(names.containsAll(expected), () -> "Expected " + expected + " in " + names);
        });
    }

    private static Set<String> metricNames(Collection<MetricData> metrics) {
        return metrics.stream().map(MetricData::getName).collect(Collectors.toCollection(TreeSet::new));
    }
}
