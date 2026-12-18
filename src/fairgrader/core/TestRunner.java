package fairgrader.core;

import java.lang.reflect.InvocationTargetException;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Executes reflective invocations inside a daemon worker thread with a
 * configurable timeout, unwrapping InvocationTargetException so callers see
 * the exact exception thrown by student code and its source line number.
 */
public final class TestRunner {

    /**
     * Outcome of executing a single test action.
     *
     * @param <T> expected return type of the test invocation
     */
    public static final class InvocationOutcome<T> {
        public final boolean completedNormally;
        public final boolean timedOut;
        public final T value;
        public final Throwable thrown;
        public final int errorLine;

        private InvocationOutcome(
                boolean completedNormally,
                boolean timedOut,
                T value,
                Throwable thrown,
                int errorLine) {
            this.completedNormally = completedNormally;
            this.timedOut = timedOut;
            this.value = value;
            this.thrown = thrown;
            this.errorLine = errorLine;
        }

        public static <T> InvocationOutcome<T> ok(T value) {
            return new InvocationOutcome<>(true, false, value, null, -1);
        }

        public static <T> InvocationOutcome<T> timeout() {
            return new InvocationOutcome<>(false, true, null, null, -1);
        }

        public static <T> InvocationOutcome<T> error(Throwable thrown, int line) {
            return new InvocationOutcome<>(false, false, null, thrown, line);
        }
    }

    private TestRunner() {
    }

    /**
     * Runs the given callable with a timeout, using a daemon thread so infinite
     * loops cannot prevent the application or JVM from exiting.
     *
     * @param action          reflective call to invoke student code
     * @param timeoutSeconds  maximum allowed execution time in seconds
     * @param targetClassName simple class name used to look up the failing line
     *                        number
     * @param <T>             return type of the action
     * @return InvocationOutcome representing normal return, timeout, or exception
     */
    public static <T> InvocationOutcome<T> runWithTimeout(
            Callable<T> action,
            int timeoutSeconds,
            String targetClassName) {

        ExecutorService executor = Executors.newSingleThreadExecutor(runnable -> {
            Thread thread = new Thread(runnable);
            thread.setDaemon(true);
            return thread;
        });

        try {
            Future<T> future = executor.submit(action);
            T result = future.get(Math.max(1, timeoutSeconds), TimeUnit.SECONDS);
            return InvocationOutcome.ok(result);
        } catch (TimeoutException e) {
            return InvocationOutcome.timeout();
        } catch (ExecutionException e) {
            Throwable wrapped = e.getCause();
            Throwable cause = (wrapped instanceof InvocationTargetException && wrapped.getCause() != null)
                    ? wrapped.getCause()
                    : wrapped;
            int line = findLineNumber(cause, targetClassName);
            return InvocationOutcome.error(cause, line);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return InvocationOutcome.error(e, -1);
        } finally {
            executor.shutdownNow();
        }
    }

    private static int findLineNumber(Throwable cause, String targetClassName) {
        if (cause == null || targetClassName == null) {
            return -1;
        }
        for (StackTraceElement frame : cause.getStackTrace()) {
            if (frame.getClassName().equals(targetClassName) && frame.getLineNumber() > 0) {
                return frame.getLineNumber();
            }
        }
        return -1;
    }
}
