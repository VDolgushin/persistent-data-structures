package ru.persistent.list;

import org.junit.jupiter.api.Test;
import ru.persistent.array.PersistentList;

import java.util.List;
import java.util.NoSuchElementException;

import static org.junit.jupiter.api.Assertions.*;

class PersistentLinkedListTest {
    @Test
    void keepsNeighboursAcrossEdits() {
        PersistentList<String> empty = new PersistentLinkedList<>();
        var ac = empty.plus("А").plus("В");
        var abc = ac.plus(1, "Б");
        var result = abc.minus(1).with(1, "Г");

        assertEquals(List.of(), empty);
        assertEquals(List.of("А", "В"), ac);
        assertEquals(List.of("А", "Б", "В"), abc);
        assertEquals(List.of("А", "Г"), result);
        assertThrows(IllegalStateException.class, () -> abc.minus(0));
        assertThrows(IndexOutOfBoundsException.class, () -> result.plus(3, "Д"));
        assertEquals(List.of("Г"), result.minus(0));
    }

    @Test
    void removesOnlyNodeContainingNull() {
        var one = new PersistentLinkedList<String>().plus(null);
        assertNull(one.get(0));
        assertTrue(one.minus(0).isEmpty());
        assertEquals(1, one.size());
    }

    @Test
    void cursorStaysOnItsVersion() {
        var old = new PersistentLinkedList<String>().plus("А").plus("Б");
        var cursor = old.listIterator(old.size());
        var view = old.subList(1, 2);
        var now = old.minus(1);

        assertFalse(cursor.hasNext());
        assertThrows(NoSuchElementException.class, cursor::next);
        assertEquals("Б", cursor.previous());
        assertEquals("А", cursor.previous());
        assertFalse(cursor.hasPrevious());
        assertThrows(NoSuchElementException.class, cursor::previous);
        assertEquals("А", cursor.next());
        assertEquals(1, cursor.nextIndex());
        assertEquals(0, cursor.previousIndex());
        assertEquals(List.of("Б"), view);
        assertThrows(UnsupportedOperationException.class, cursor::remove);
        assertThrows(UnsupportedOperationException.class, () -> cursor.set("В"));
        assertThrows(UnsupportedOperationException.class, () -> cursor.add("В"));
        assertThrows(UnsupportedOperationException.class, () -> now.subList(0, 0).clear());
        assertThrows(UnsupportedOperationException.class, () -> view.subList(0, 0).clear());
        assertThrows(UnsupportedOperationException.class, () -> now.removeIf(x -> false));
    }

    @Test
    void emptyListRejectsEvenNoOpMutations() {
        List<String> empty = new PersistentLinkedList<>();
        assertAll(
                () -> assertThrows(UnsupportedOperationException.class, () -> empty.add("А")),
                () -> assertThrows(UnsupportedOperationException.class, () -> empty.add(0, "А")),
                () -> assertThrows(UnsupportedOperationException.class, () -> empty.addAll(List.of())),
                () -> assertThrows(UnsupportedOperationException.class, () -> empty.addAll(0, List.of())),
                () -> assertThrows(UnsupportedOperationException.class, () -> empty.set(0, "А")),
                () -> assertThrows(UnsupportedOperationException.class, () -> empty.remove(0)),
                () -> assertThrows(UnsupportedOperationException.class, () -> empty.remove("А")),
                () -> assertThrows(UnsupportedOperationException.class, () -> empty.removeAll(List.of())),
                () -> assertThrows(UnsupportedOperationException.class, () -> empty.retainAll(List.of())),
                () -> assertThrows(UnsupportedOperationException.class, empty::clear),
                () -> assertThrows(UnsupportedOperationException.class, () -> empty.removeIf(x -> true)),
                () -> assertThrows(UnsupportedOperationException.class, () -> empty.replaceAll(x -> x)),
                () -> assertThrows(UnsupportedOperationException.class, () -> empty.sort(null)),
                () -> assertThrows(UnsupportedOperationException.class, () -> empty.iterator().remove())
        );
    }
}
