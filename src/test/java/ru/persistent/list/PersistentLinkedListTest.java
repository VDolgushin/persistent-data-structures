package ru.persistent.list;

import org.junit.jupiter.api.Test;
import ru.persistent.array.PersistentList;

import java.util.List;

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
}
