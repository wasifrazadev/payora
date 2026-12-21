package com.payora.backend.support;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import com.payora.backend.common.ErrorCode;
import com.payora.backend.common.exception.AppException;

public final class Concurrent {

    private Concurrent() {}

    public record Outcome<T>(T value, Throwable error) {
        public boolean ok() { return error == null; }
        public ErrorCode code() { return error instanceof AppException e ? e.getErrorCode() : null; }
    }

    public static <T> List<Outcome<T>> runTogether(List<Callable<T>> tasks) {
        ExecutorService pool = Executors.newFixedThreadPool(tasks.size());
        CountDownLatch ready = new CountDownLatch(tasks.size());
        CountDownLatch go = new CountDownLatch(1);
        try {
            List<Future<Outcome<T>>> futures = new ArrayList<>();
            for (Callable<T> task : tasks) {
                futures.add(pool.submit(() -> {
                    ready.countDown();
                    go.await();
                    try {
                        return new Outcome<T>(task.call(), null);
                    } catch (Throwable t) {
                        return new Outcome<T>(null, t);
                    }
                }));
            }
            ready.await();
            go.countDown();

            List<Outcome<T>> results = new ArrayList<>();
            for (Future<Outcome<T>> future : futures) {
                results.add(future.get(90, TimeUnit.SECONDS));
            }
            return results;
        } catch (Exception e) {
            throw new IllegalStateException("Concurrent run failed", e);
        } finally {
            pool.shutdownNow();
        }
    }

    public static <T> List<Throwable> unexpected(List<Outcome<T>> results, ErrorCode... allowed) {
        Set<ErrorCode> ok = Set.copyOf(Arrays.asList(allowed));
        return results.stream()
                .filter(o -> !o.ok() && !(o.code() != null && ok.contains(o.code())))
                .map(Outcome::error)
                .toList();
    }
}