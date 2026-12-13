/*
 * Copyright The Original Author or Authors
 * SPDX-License-Identifier: Apache-2.0
 */

package io.jenkins.plugins.opentelemetry.init;

import hudson.Extension;
import io.jenkins.plugins.opentelemetry.api.OpenTelemetryLifecycleListener;
import io.jenkins.plugins.opentelemetry.api.ReconfigurableOpenTelemetry;
import io.opentelemetry.api.OpenTelemetry;
import io.opentelemetry.instrumentation.runtimemetrics.java17.JfrFeature;
import io.opentelemetry.instrumentation.runtimemetrics.java17.RuntimeMetrics;
import io.opentelemetry.sdk.autoconfigure.spi.ConfigProperties;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.annotation.PostConstruct;
import javax.inject.Inject;
import jenkins.YesNoMaybe;

/**
 * Inspired by io.opentelemetry.instrumentation.javaagent.runtimemetrics.RuntimeMetricsInstaller
 * TODO support reconfiguration of <code>otel.instrumentation.runtime-metrics.enabled=false</code>
 */
@Extension(dynamicLoadable = YesNoMaybe.MAYBE, optional = true)
public class JvmMonitoringInitializer implements OpenTelemetryLifecycleListener {

    private static final Logger LOGGER = Logger.getLogger(JvmMonitoringInitializer.class.getName());

    @Inject
    protected ReconfigurableOpenTelemetry openTelemetry;

    private RuntimeMetrics runtimeMetrics;

    @PostConstruct
    public void postConstruct() {
        ConfigProperties config = openTelemetry.getConfig();
        boolean defaultEnabled = config.getBoolean("otel.instrumentation.common.default-enabled", true);
        if (!config.getBoolean("otel.instrumentation.runtime-metrics.enabled", defaultEnabled)) {
            LOGGER.log(
                    Level.FINE,
                    "Jenkins Controller JVM is disabled by config and reconfiguration requires restart ...");
            return;
        }

        LOGGER.log(Level.FINE, "Start monitoring Jenkins Controller JVM...");
        runtimeMetrics = buildRuntimeMetrics(openTelemetry);
    }

    /**
     * JMX (Java 8+) collects class, CPU, GC, memory pool, thread and, with experimental telemetry, buffer pool
     * metrics. The JFR features disabled by default ({@link JfrFeature#BUFFER_METRICS},
     * {@link JfrFeature#CLASS_LOAD_METRICS}, {@link JfrFeature#CPU_UTILIZATION_METRICS},
     * {@link JfrFeature#GC_DURATION_METRICS}, {@link JfrFeature#MEMORY_POOL_METRICS} and
     * {@link JfrFeature#THREAD_METRICS}) produce the same metric names, so they are left disabled to avoid
     * exporting each of these metrics twice under the {@code runtime-telemetry-java8} and
     * {@code runtime-telemetry-java17} scopes.
     */
    static RuntimeMetrics buildRuntimeMetrics(OpenTelemetry openTelemetry) {
        return RuntimeMetrics.builder(openTelemetry).emitExperimentalTelemetry().build();
    }
}
