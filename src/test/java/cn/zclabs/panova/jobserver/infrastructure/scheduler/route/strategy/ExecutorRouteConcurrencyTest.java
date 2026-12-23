/*
 * Copyright (c) 2026 ZCLabs (https://panova.zclabs.dev).
 *
 * This file is part of Panova Job Server and is licensed under the
 * GNU General Public License, Version 3.0.
 * SPDX-License-Identifier: GPL-3.0-only
 */

package cn.zclabs.panova.jobserver.infrastructure.scheduler.route.strategy;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.function.BiFunction;
import java.util.stream.IntStream;
import org.junit.jupiter.api.Test;

/**
 * 覆盖同一任务的重叠触发和在线节点变动，验证内层路由状态不会并发损坏
 *
 * @author payne.zhuang
 * @since 1.0.0 - 2026-07-12
 */
class ExecutorRouteConcurrencyTest {

    @Test
    void lruHandlesConcurrentTriggersWithChangingAddressSnapshots() throws Exception {
        assertConcurrentRouting(new ExecutorRouteLRU()::route);
    }

    @Test
    void lfuHandlesConcurrentTriggersWithChangingAddressSnapshots() throws Exception {
        assertConcurrentRouting(new ExecutorRouteLFU()::route);
    }

    private void assertConcurrentRouting(BiFunction<Integer, List<String>, String> route) throws Exception {
        List<String> all = IntStream.range(0, 30).mapToObj(index -> "http://executor-%d".formatted(index)).toList();
        List<String> subset = all.subList(0, 15);
        CountDownLatch ready = new CountDownLatch(8);
        CountDownLatch start = new CountDownLatch(1);
        List<Future<?>> results = new ArrayList<>();
        try (var workers = Executors.newVirtualThreadPerTaskExecutor()) {
            try {
                for (int worker = 0; worker < 8; worker++) {
                    int offset = worker;
                    results.add(workers.submit(() -> {
                        ready.countDown();
                        if (!start.await(5, TimeUnit.SECONDS)) {
                            throw new IllegalStateException("Timed out waiting for route callers");
                        }
                        for (int iteration = 0; iteration < 1000; iteration++) {
                            List<String> addresses = (iteration + offset) % 2 == 0 ? all : subset;
                            assertThat(addresses).contains(route.apply(2143339, addresses));
                        }
                        return null;
                    }));
                }
                assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
                start.countDown();
                for (Future<?> result : results) {
                    result.get(15, TimeUnit.SECONDS);
                }
            } finally {
                start.countDown();
            }
        }
    }
}
