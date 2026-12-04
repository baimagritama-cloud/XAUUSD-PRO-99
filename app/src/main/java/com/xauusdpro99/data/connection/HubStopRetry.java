package com.xauusdpro99.data.connection;

final class HubStopRetry {
    interface Stop { void run() throws Throwable; }
    interface Schedule { void later(Runnable task, long delay); }
    interface Failure { void report(Throwable error); }
    static void attempt(Stop stop, Runnable release, Schedule schedule, Failure failure, long delay) {
        try { stop.run(); }
        catch (Throwable error) {
            failure.report(error);
            schedule.later(() -> attempt(stop, release, schedule, failure, Math.min(60000L, delay * 2)), delay);
            return;
        }
        release.run();
    }
}
