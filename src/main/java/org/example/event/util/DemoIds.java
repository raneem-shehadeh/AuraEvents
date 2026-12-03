package org.example.event.util;

import java.util.concurrent.atomic.AtomicInteger;

public final class DemoIds {
    private static final AtomicInteger NEXT = new AtomicInteger(1000);

    private DemoIds() {}

    public static int next() {
        return NEXT.incrementAndGet();
    }
}
