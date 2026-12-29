package xyz.emlyn.patchextension.shared;

import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import android.os.Handler;
import android.os.Looper;

public final class Threads {
    private static final Handler main = new Handler(Looper.getMainLooper());
    private static final ExecutorService bg = Executors.newFixedThreadPool(4);

    private Threads() {
    }

    public static boolean isMain() {
        return Looper.myLooper() == Looper.getMainLooper();
    }

    // always posts, even from the main thread
    public static void main(Runnable r) {
        main.post(r);
    }

    public static void bg(Runnable r) {
        bg.execute(r);
    }
}
