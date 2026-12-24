package com.gathin.tvhome.m3;

import android.os.Process;
import android.util.Log;

import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/**
 * Home's background threads, shared by every Home the process ever builds (Launcher settings rebuild it) and gone
 * after half a minute without work. Reading and drawing have their own, so a slow add-on never holds up the hero.
 */
final class M3Work {
    private M3Work() { }

    /** Rows, add-on catalogs, the weather: may wait for the network. */
    static final ThreadPoolExecutor DATA = pool("m3-data", 3, Process.THREAD_PRIORITY_BACKGROUND);
    /** Pictures: downloads, decoding and the title cards. */
    static final ThreadPoolExecutor IMAGES = pool("m3-img", 3, Process.THREAD_PRIORITY_BACKGROUND);
    /** The hero's own drawing: never waits for anything, and at nearly full speed, as you are looking at it. */
    static final ThreadPoolExecutor HERO = pool("m3-hero", 2, Process.THREAD_PRIORITY_DEFAULT + Process.THREAD_PRIORITY_LESS_FAVORABLE);

    private static ThreadPoolExecutor pool(String name, int threads, int priority) {
        ThreadPoolExecutor p = new ThreadPoolExecutor(threads, threads, 30, TimeUnit.SECONDS, new LinkedBlockingQueue<>(), r -> {
            Thread t = new Thread(() -> {
                Process.setThreadPriority(priority);
                r.run();
            }, name);
            t.setDaemon(true);
            return t;
        });
        p.allowCoreThreadTimeOut(true);
        return p;
    }

    /** Runs work in a pool. What goes wrong there (another app's bad data, no memory left) must not end the launcher. */
    static void run(ThreadPoolExecutor in, Runnable work) {
        in.execute(() -> {
            try {
                work.run();
            } catch (RuntimeException | OutOfMemoryError e) {
                Log.w(M3Data.TAG, "background work: " + e.getClass().getSimpleName());   // no message: it may hold a link
            }
        });
    }
}
