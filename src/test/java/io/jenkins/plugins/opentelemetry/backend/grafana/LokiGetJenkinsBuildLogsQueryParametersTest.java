/*
 * Copyright The Original Author or Authors
 * SPDX-License-Identifier: Apache-2.0
 */

package io.jenkins.plugins.opentelemetry.backend.grafana;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Arrays;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Collectors;
import org.junit.jupiter.api.Test;

class LokiGetJenkinsBuildLogsQueryParametersTest {

    @Test
    void instantToEpochNanosWithMillisecondPrecision() {
        // build start times come from Instant.ofEpochMilli(run.getStartTimeInMillis())
        Instant instant = Instant.ofEpochMilli(1_796_814_395_700L);

        assertEquals(1_796_814_395_700_000_000L, LokiGetJenkinsBuildLogsQueryParameters.instantToEpochNanos(instant));
    }

    @Test
    void instantToEpochNanosWithNanosecondPrecision() {
        Instant instant = Instant.ofEpochSecond(1_796_814_395L, 123_456_789L);

        assertEquals(1_796_814_395_123_456_789L, LokiGetJenkinsBuildLogsQueryParameters.instantToEpochNanos(instant));
    }

    @Test
    void instantToEpochNanosAtEpoch() {
        assertEquals(0L, LokiGetJenkinsBuildLogsQueryParameters.instantToEpochNanos(Instant.EPOCH));
    }

    @Test
    void queryStartsAtBuildStartTime() {
        Instant buildStart = Instant.ofEpochMilli(1_796_814_395_700L);

        Map<String, String> query = queryParameters(newQueryParameters(buildStart, Optional.empty()));

        assertEquals("1796814395700000000", query.get("start"));
    }

    @Test
    void queryStartIsBeforeEndForShortBuild() {
        // build starting at xx.900 and lasting 150 ms ends in the next second
        Instant buildStart = Instant.ofEpochMilli(1_796_814_527_900L);
        Instant buildEnd = buildStart.plusMillis(150);

        Map<String, String> query = queryParameters(newQueryParameters(buildStart, Optional.of(buildEnd)));

        long start = Long.parseLong(query.get("start"));
        long end = Long.parseLong(query.get("end"));
        assertEquals(1_796_814_527_900_000_000L, start);
        assertEquals(1_796_814_528_050_000_000L, end);
        assertTrue(start < end, "Loki rejects queries whose start is not before end");
    }

    private static LokiGetJenkinsBuildLogsQueryParameters newQueryParameters(
            Instant startTime, Optional<Instant> endTime) {
        return new LokiGetJenkinsBuildLogsQueryParameters(
                "my-job",
                1,
                "4bf92f3577b34da6a3ce929d0e0e4736",
                Optional.empty(),
                startTime,
                endTime,
                "jenkins",
                Optional.empty());
    }

    private static Map<String, String> queryParameters(LokiGetJenkinsBuildLogsQueryParameters parameters) {
        String rawQuery = URI.create(
                        parameters.toHttpRequest("http://localhost:3100").getRequestUri())
                .getRawQuery();
        return Arrays.stream(rawQuery.split("&"))
                .map(parameter -> parameter.split("=", 2))
                .collect(Collectors.toMap(
                        keyValue -> keyValue[0], keyValue -> URLDecoder.decode(keyValue[1], StandardCharsets.UTF_8)));
    }
}
