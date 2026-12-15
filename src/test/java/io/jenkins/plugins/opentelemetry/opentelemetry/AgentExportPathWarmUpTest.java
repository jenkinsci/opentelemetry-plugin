/*
 * Copyright The Original Author or Authors
 * SPDX-License-Identifier: Apache-2.0
 */

package io.jenkins.plugins.opentelemetry.opentelemetry;

import static org.junit.jupiter.api.Assertions.assertEquals;

import io.opentelemetry.sdk.common.CompletableResultCode;
import io.opentelemetry.sdk.logs.data.LogRecordData;
import io.opentelemetry.sdk.logs.export.LogRecordExporter;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.util.Collection;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import org.junit.jupiter.api.Test;

public class AgentExportPathWarmUpTest {

    @Test
    public void exportsTwoLogRecordsWithEachProtocol() {
        assertEquals(4, AgentExportPathWarmUp.run(), "two non-empty export requests per protocol");
    }

    @Test
    public void exportsTwoLogRecordsToTheHttpLoopbackEndpoint() {
        assertEquals(2, AgentExportPathWarmUp.runHttp(), "two non-empty OTLP/HTTP export requests");
    }

    @Test
    public void exportsTwoLogRecordsToTheGrpcLoopbackEndpoint() {
        assertEquals(2, AgentExportPathWarmUp.runGrpc(), "two non-empty OTLP/gRPC export requests");
    }

    @Test
    public void countsExportsThatSucceed() {
        TestExporter exporter = new TestExporter(CompletableResultCode::ofSuccess);
        assertEquals(2, AgentExportPathWarmUp.export(exporter));
        assertEquals(2, exporter.exports.get());
    }

    @Test
    public void doesNotCountAnExportThatFailedBeforeTheWait() {
        // the processor forgets a completed export: a forceFlush() after it would succeed
        TestExporter exporter = new TestExporter(CompletableResultCode::ofFailure);
        assertEquals(0, AgentExportPathWarmUp.export(exporter));
        assertEquals(2, exporter.exports.get());
    }

    @Test
    public void doesNotCountAnExportThatFailsAfterItReturned() {
        TestExporter exporter = new TestExporter(() -> {
            CompletableResultCode result = new CompletableResultCode();
            CompletableFuture.delayedExecutor(50, TimeUnit.MILLISECONDS).execute(result::fail);
            return result;
        });
        assertEquals(0, AgentExportPathWarmUp.export(exporter));
    }

    @Test
    public void doesNotCountAnExportThatThrew() {
        TestExporter exporter = new TestExporter(() -> {
            throw new IllegalStateException("export failure");
        });
        assertEquals(0, AgentExportPathWarmUp.export(exporter));
        assertEquals(2, exporter.exports.get());
    }

    private static final class TestExporter implements LogRecordExporter {
        private final Supplier<CompletableResultCode> results;
        final AtomicInteger exports = new AtomicInteger();

        TestExporter(Supplier<CompletableResultCode> results) {
            this.results = results;
        }

        @Override
        public CompletableResultCode export(Collection<LogRecordData> logs) {
            exports.incrementAndGet();
            return results.get();
        }

        @Override
        public CompletableResultCode flush() {
            return CompletableResultCode.ofSuccess();
        }

        @Override
        public CompletableResultCode shutdown() {
            return CompletableResultCode.ofSuccess();
        }
    }

    @Test
    public void endpointOfAnIpv4Address() throws Exception {
        InetAddress loopback = InetAddress.getByAddress(new byte[] {127, 0, 0, 1});
        assertEquals(
                "http://127.0.0.1:4318/v1/logs",
                AgentExportPathWarmUp.endpoint(new InetSocketAddress(loopback, 4318), "/v1/logs"));
        assertEquals(
                "http://127.0.0.1:4317", AgentExportPathWarmUp.endpoint(new InetSocketAddress(loopback, 4317), null));
    }

    @Test
    public void endpointOfAnIpv6AddressIsBracketed() throws Exception {
        byte[] ipv6Loopback = new byte[16];
        ipv6Loopback[15] = 1;
        InetAddress loopback = InetAddress.getByAddress(ipv6Loopback);
        assertEquals(
                "http://[0:0:0:0:0:0:0:1]:4318/v1/logs",
                AgentExportPathWarmUp.endpoint(new InetSocketAddress(loopback, 4318), "/v1/logs"));
    }
}
