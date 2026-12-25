package ru.persistent.map;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Random;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PersistentHamtMapTest {
    /** Key with a chosen hash code, to place keys in chosen branches of the trie. */
    private record Key(String name, int hash) {
        @Override public boolean equals(Object o) {
            return o instanceof Key k && k.name.equals(name);
        }

        @Override public int hashCode() {
            return hash;
        }
    }

    @Test
    void addsReplacesAndReadsKeys() {
        var empty = new PersistentHamtMap<String, Integer>();
        var one = empty.plus("a", 1);
        var two = one.plus("b", 2);
        var replaced = two.plus("a", 10);

        assertEquals(Map.of(), empty);
        assertEquals(Map.of("a", 1), one);
        assertEquals(Map.of("a", 1, "b", 2), two);
        assertEquals(Map.of("a", 10, "b", 2), replaced);
        assertEquals(2, replaced.size());
        assertNull(replaced.get("missing"));
        assertFalse(replaced.containsKey("missing"));
    }

    @Test
    void distinguishesNullFromMissingKey() {
        var empty = new PersistentHamtMap<String, Integer>();
        var one = empty.plus(null, null);
        assertTrue(one.containsKey(null));
        assertNull(one.get(null));
        assertFalse(one.containsKey("missing"));
        assertTrue(one.containsValue(null));
        assertSame(one, one.minus("missing"));
        assertTrue(one.minus(null).isEmpty());
        assertEquals(1, one.size());
    }

    @Test
    void anyVersionCanBeUpdated() {
        var v1 = new PersistentHamtMap<String, Integer>().plus("a", 1);
        var v2 = v1.plus("b", 2);
        var branch = v1.plus("c", 3);
        var branchOfOld = v1.minus("a");

        assertEquals(Map.of("a", 1), v1);
        assertEquals(Map.of("a", 1, "b", 2), v2);
        assertEquals(Map.of("a", 1, "c", 3), branch);
        assertEquals(Map.of(), branchOfOld);
    }

    @Test
    void equalHashesShareACollisionNode() {
        var a = new Key("a", 42);
        var b = new Key("b", 42);
        var c = new Key("c", 42);
        var three = new PersistentHamtMap<Key, Integer>().plus(a, 1).plus(b, 2).plus(c, 3);
        var replaced = three.plus(new Key("b", 42), 20);
        var withoutB = replaced.minus(b);

        assertEquals(Map.of(a, 1, b, 2, c, 3), three);
        assertEquals(Map.of(a, 1, b, 20, c, 3), replaced);
        assertEquals(Map.of(a, 1, c, 3), withoutB);
        assertEquals(Map.of(c, 3), withoutB.minus(a));
        assertEquals(Map.of(), withoutB.minus(a).minus(c));
    }

    @Test
    void collisionNodeSplitsWhenADifferentHashArrives() {
        // 42 and 42 + 32 share the lowest five bits, so they meet in the same branch.
        var a = new Key("a", 42);
        var b = new Key("b", 42);
        var other = new Key("other", 42 + 32);
        var map = new PersistentHamtMap<Key, Integer>().plus(a, 1).plus(b, 2).plus(other, 3);

        assertEquals(Map.of(a, 1, b, 2, other, 3), map);
        assertEquals(Map.of(a, 1, other, 3), map.minus(b));
        assertEquals(Map.of(other, 3), map.minus(b).minus(a));
    }

    @Test
    void keysDifferingOnlyInTheHighestBitsGoDeep() {
        // After spreading h ^ (h >>> 16) these hashes become 0x00000001,
        // 0x40000001 and 0x80000001: they differ only in bits 30 and 31,
        // so they separate only at the seventh level of the trie.
        var low = new Key("low", 0x0000_0001);
        var high = new Key("high", 0x4000_4001);
        var top = new Key("top", 0x8000_8001);
        var map = new PersistentHamtMap<Key, Integer>().plus(low, 1).plus(high, 2).plus(top, 3);

        assertEquals(Map.of(low, 1, high, 2, top, 3), map);
        assertEquals(Map.of(high, 2, top, 3), map.minus(low));
        assertEquals(Map.of(top, 3), map.minus(low).minus(high));
        assertEquals(3, map.entrySet().stream().count());
    }

    @Test
    void branchThirtyOneIsOrderedAfterTheOthers() {
        // All three share branch 1 at the first level. At the second level
        // they take branches 0, 31 and 15; bit 31 is the sign bit of an int.
        var first = new Key("first", 1);
        var last = new Key("last", 1 + (31 << 5));
        var middle = new Key("middle", 1 + (15 << 5));
        var map = new PersistentHamtMap<Key, Integer>().plus(first, 1).plus(last, 31).plus(middle, 15);

        assertEquals(1, map.get(first));
        assertEquals(31, map.get(last));
        assertEquals(15, map.get(middle));
        assertEquals(Map.of(first, 1, middle, 15), map.minus(last));
    }

    @Test
    void removingAbsentKeyReturnsTheSameVersion() {
        var map = new PersistentHamtMap<String, Integer>().plus("a", 1);
        assertSame(map, map.minus("b"));
        assertSame(map, map.minus(null));
    }

    @Test
    void iteratorVisitsEachEntryOnce() {
        var map = new PersistentHamtMap<Integer, Integer>();
        for (int i = 0; i < 1000; i++) {
            map = map.plus(i, i * i);
        }
        var seen = new HashMap<Integer, Integer>();
        var it = map.entrySet().iterator();
        while (it.hasNext()) {
            var e = it.next();
            assertNull(seen.put(e.getKey(), e.getValue()));
        }
        assertThrows(NoSuchElementException.class, it::next);
        assertEquals(1000, seen.size());
        assertEquals(seen, map);
    }

    @Test
    void randomBranchingHistoryMatchesHashMap() {
        Random random = new Random(18);
        List<PersistentHamtMap<Integer, Integer>> versions = new ArrayList<>();
        List<Map<Integer, Integer>> snapshots = new ArrayList<>();
        versions.add(new PersistentHamtMap<>());
        snapshots.add(new HashMap<>());

        for (int step = 0; step < 400; step++) {
            int from = random.nextInt(versions.size());
            Integer key = step % 13 == 0 ? null : random.nextInt(64);
            Integer value = step % 7 == 0 ? null : step;
            Map<Integer, Integer> reference = new HashMap<>(snapshots.get(from));
            PersistentHamtMap<Integer, Integer> next;
            if (random.nextInt(3) == 0) {
                next = versions.get(from).minus(key);
                reference.remove(key);
            } else {
                next = versions.get(from).plus(key, value);
                reference.put(key, value);
            }
            versions.add(next);
            snapshots.add(reference);
        }
        for (int i = 0; i < versions.size(); i++) {
            assertEquals(snapshots.get(i), versions.get(i), "version " + i);
            assertEquals(snapshots.get(i).hashCode(), versions.get(i).hashCode(), "version " + i);
        }
    }

    @Test
    void standardViewsAndMutatorsAreReadOnly() {
        var m = new PersistentHamtMap<String, Integer>().plus("a", 1);
        assertThrows(UnsupportedOperationException.class, () -> m.put("a", 2));
        assertThrows(UnsupportedOperationException.class, () -> m.remove("a"));
        assertThrows(UnsupportedOperationException.class, m::clear);
        assertThrows(UnsupportedOperationException.class, () -> m.merge("a", 2, Integer::sum));
        assertThrows(UnsupportedOperationException.class, () -> m.keySet().clear());
        assertThrows(UnsupportedOperationException.class, () -> m.values().remove(1));
        var it = m.entrySet().iterator();
        assertThrows(UnsupportedOperationException.class, () -> it.next().setValue(8));
        assertThrows(UnsupportedOperationException.class, it::remove);
        assertEquals(Map.of("a", 1), m);
    }
}
