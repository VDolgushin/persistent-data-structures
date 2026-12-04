package ru.persistent.map;

import java.util.Map;
import java.util.NoSuchElementException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class PersistentHashMapTest {
    private record Key(String name) {
        @Override public int hashCode() { return 7; }
    }

    @Test
    void collidingKeysKeepIndependentHistories() {
        var a = new Key("А");
        var b = new Key("Б");
        PersistentMap<Key, Integer> empty = new PersistentHashMap<>();
        var old = empty.plus(a, 111).plus(b, 5);
        var cursor = old.entrySet().iterator();
        var updated = old.plus(new Key("А"), 222);
        var removed = updated.minus(a);

        assertEquals(111, old.get(a));
        assertEquals(222, updated.get(a));
        assertEquals(2, updated.size());
        assertEquals(Map.of(b, 5), removed);
        assertFalse(removed.containsKey(a));
        assertThrows(IllegalStateException.class, () -> old.minus(a));
        assertEquals(Map.entry(b, 5), cursor.next());
        assertEquals(Map.entry(a, 111), cursor.next());
        assertFalse(cursor.hasNext());
        assertThrows(NoSuchElementException.class, cursor::next);
    }

    @Test
    void distinguishesNullFromMissingKey() {
        var empty = new PersistentHashMap<String, Integer>();
        assertSame(empty, empty.minus("missing"));
        var one = empty.plus(null, null);
        assertTrue(one.containsKey(null));
        assertNull(one.get(null));
        assertFalse(one.containsKey("missing"));
        assertTrue(one.containsValue(null));
        assertSame(one, one.minus("missing"));
        var sameValue = one.plus(null, null);
        assertThrows(IllegalStateException.class, () -> one.minus("missing"));
        assertThrows(IllegalStateException.class, () -> one.plus(null, 3));
        assertTrue(sameValue.minus(null).isEmpty());
        assertEquals(1, one.size());
    }
}
