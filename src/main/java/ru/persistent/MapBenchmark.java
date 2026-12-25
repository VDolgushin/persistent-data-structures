package ru.persistent;

import ru.persistent.map.PersistentHamtMap;
import ru.persistent.map.PersistentHashMap;
import ru.persistent.map.PersistentMap;

/**
 * Compares the reading speed of the fat-node map and the HAMT. Every key is
 * rewritten several times before reading, so in the fat-node map each value
 * field holds a history of that length. The best of three runs is printed.
 */
public final class MapBenchmark {
    private static final int KEYS = 1_000;
    private static final int READS = 1_000;

    private MapBenchmark() { }

    /**
     * Prints the average time of one {@code get} in the latest version
     * after 1 and after 1000 updates of every key.
     *
     * @param args unused
     */
    public static void main(String[] args) {
        measure(false);
        measure(true);
    }

    /** The first call only warms up the JIT compiler; the second one prints. */
    private static void measure(boolean print) {
        for (int rounds : new int[] {1, 1_000}) {
            double fat = Double.MAX_VALUE;
            double hamt = Double.MAX_VALUE;
            for (int run = 0; run < 3; run++) {
                fat = Math.min(fat, nanosPerGet(new PersistentHashMap<>(), rounds));
                hamt = Math.min(hamt, nanosPerGet(new PersistentHamtMap<>(), rounds));
            }
            if (print) {
                System.out.printf("updates per key %5d: fat-node %6.1f ns per get, HAMT %6.1f ns per get%n",
                        rounds, fat, hamt);
            }
        }
    }

    private static double nanosPerGet(PersistentMap<Integer, Integer> empty, int rounds) {
        PersistentMap<Integer, Integer> map = empty;
        for (int round = 0; round < rounds; round++) {
            for (int key = 0; key < KEYS; key++) {
                map = map.plus(key, round);
            }
        }
        long sum = 0;
        long start = System.nanoTime();
        for (int pass = 0; pass < READS; pass++) {
            for (int key = 0; key < KEYS; key++) {
                sum += map.get(key);
            }
        }
        long elapsed = System.nanoTime() - start;
        if (sum != (long) READS * KEYS * (rounds - 1)) {
            throw new AssertionError("wrong sum " + sum);
        }
        return (double) elapsed / ((long) READS * KEYS);
    }
}
