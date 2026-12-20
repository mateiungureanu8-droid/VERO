package dev.unstablecore;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.function.BooleanSupplier;

/** A tiny server-tick scheduler. Ticked from ServerTickEvents.END_SERVER_TICK. */
public final class Tasks {
    private Tasks() {}

    private static final class Task {
        int wait;
        final BooleanSupplier step; // returns true when finished
        Task(int wait, BooleanSupplier step) { this.wait = wait; this.step = step; }
    }

    private static final List<Task> TASKS = new ArrayList<>();
    private static final List<Task> ADDED = new ArrayList<>();

    /** Runs once after the given number of ticks. */
    public static void later(int ticks, Runnable r) {
        ADDED.add(new Task(Math.max(0, ticks), () -> { r.run(); return true; }));
    }

    /** Runs every tick until the step returns true. */
    public static void repeat(BooleanSupplier step) {
        ADDED.add(new Task(0, step));
    }

    public static void tick() {
        TASKS.addAll(ADDED);
        ADDED.clear();
        Iterator<Task> it = TASKS.iterator();
        while (it.hasNext()) {
            Task t = it.next();
            if (t.wait > 0) { t.wait--; continue; }
            boolean done;
            try {
                done = t.step.getAsBoolean();
            } catch (RuntimeException e) {
                UnstableCore.LOG.error("UnstableCore task failed", e);
                done = true;
            }
            if (done) it.remove();
        }
    }

    public static void clear() {
        TASKS.clear();
        ADDED.clear();
    }
}
