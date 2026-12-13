package com.bloodbridge.presentation.javafx;

import javafx.concurrent.Task;

import java.util.Objects;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.function.Consumer;
import java.util.function.Supplier;

/**
 * Runs blocking repository/service calls on a daemon background thread pool
 * and delivers results back onto the JavaFX Application Thread.
 */
public final class AsyncTaskRunner {

    private final ExecutorService executor;

    public AsyncTaskRunner() {
        this.executor = Executors.newFixedThreadPool(2, runnable -> {
            Thread thread = new Thread(runnable, "bloodbridge-ui-worker");
            thread.setDaemon(true);
            return thread;
        });
    }

    public <T> void run(
            Supplier<T> backgroundWork,
            Consumer<T> onSuccess,
            Consumer<Throwable> onError
    ) {
        Objects.requireNonNull(backgroundWork, "Background task must not be null");
        Task<T> task = new Task<>() {
            @Override
            protected T call() {
                return backgroundWork.get();
            }
        };

        task.setOnSucceeded(event -> {
            if (onSuccess != null) {
                onSuccess.accept(task.getValue());
            }
        });
        task.setOnFailed(event -> {
            if (onError != null) {
                onError.accept(task.getException());
            }
        });

        executor.submit(task);
    }

    public void shutdown() {
        executor.shutdownNow();
    }
}
