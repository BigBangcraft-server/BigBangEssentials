package com.pedrodalben.bigbangessentials.holograms.metrics;

import java.lang.management.ManagementFactory;
import java.util.Arrays;
import java.util.Locale;

/** Server-thread measurements. Sorting and formatting only happen on demand. */
public final class TickProfiler {
    private final java.lang.management.ThreadMXBean threads = ManagementFactory.getThreadMXBean();
    private final long[] elapsed = new long[1200];
    private final long[] cpu = new long[elapsed.length];
    private final long[] allocations = new long[elapsed.length];
    private int cursor;
    private int count;
    private long start, startCpu, startBytes;

    private long cpuTime() {
        return threads.isCurrentThreadCpuTimeSupported() ? threads.getCurrentThreadCpuTime() : -1;
    }

    private long allocated() {
        if (threads instanceof com.sun.management.ThreadMXBean bean && bean.isThreadAllocatedMemorySupported()
            && bean.isThreadAllocatedMemoryEnabled()) return bean.getCurrentThreadAllocatedBytes();
        return -1;
    }

    public void begin() {
        startBytes = allocated();
        startCpu = cpuTime();
        start = System.nanoTime();
    }

    public void end() {
        elapsed[cursor] = System.nanoTime() - start;
        cpu[cursor] = startCpu < 0 ? -1 : cpuTime() - startCpu;
        allocations[cursor] = startBytes < 0 ? -1 : allocated() - startBytes;
        cursor = (cursor + 1) % elapsed.length;
        count = Math.min(count + 1, elapsed.length);
    }

    private String average(long[] samples, double unit) {
        long total = 0;
        for (int i = 0; i < count; i++) {
            if (samples[i] < 0) return "n/d";
            total += samples[i];
        }
        return String.format(Locale.ROOT, "%.3f", total / unit / count);
    }

    public String summary() {
        if (count == 0) return "Sem amostras de ticks";
        long[] sorted = Arrays.copyOf(elapsed, count);
        Arrays.sort(sorted);
        return String.format(Locale.ROOT,
            "Hologramas (%d ticks) p50 %.3f ms | p95 %.3f ms | CPU %s ms/tick | alocação %s KiB/tick",
            count, sorted[(count - 1) / 2] / 1e6, sorted[(int) Math.ceil(count * .95) - 1] / 1e6,
            average(cpu, 1e6), average(allocations, 1024));
    }
}
