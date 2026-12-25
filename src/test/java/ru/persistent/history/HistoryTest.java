package ru.persistent.history;

import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import ru.persistent.array.PersistentArray;
import ru.persistent.array.PersistentList;
import ru.persistent.list.PersistentLinkedList;
import ru.persistent.map.PersistentHamtMap;
import ru.persistent.map.PersistentHashMap;
import ru.persistent.map.PersistentMap;

import static org.junit.jupiter.api.Assertions.*;

class HistoryTest {
    @Test
    void undoAndRedoWalkBackAndForth() {
        var history = new History<PersistentList<String>>(new PersistentLinkedList<>());
        history.apply(list -> list.plus("a"));
        history.apply(list -> list.plus("b"));

        assertEquals(List.of("a", "b"), history.current());
        assertEquals(List.of("a"), history.undo());
        assertEquals(List.of(), history.undo());
        assertFalse(history.canUndo());
        assertEquals(List.of("a"), history.redo());
        assertEquals(List.of("a", "b"), history.redo());
        assertFalse(history.canRedo());
    }

    @Test
    void worksForEveryStructure() {
        List<PersistentList<Integer>> lists = List.of(new PersistentArray<>(), new PersistentLinkedList<>());
        for (var empty : lists) {
            var history = new History<>(empty);
            history.apply(list -> list.plus(1));
            history.apply(list -> list.with(0, 2));
            assertEquals(List.of(1), history.undo());
            assertEquals(List.of(2), history.redo());
        }
        List<PersistentMap<String, Integer>> maps = List.of(new PersistentHashMap<>(), new PersistentHamtMap<>());
        for (var empty : maps) {
            var history = new History<>(empty);
            history.apply(map -> map.plus("k", 1));
            history.apply(map -> map.minus("k"));
            assertEquals(Map.of("k", 1), history.undo());
            assertEquals(Map.of(), history.redo());
        }
    }

    @Test
    void newChangeAfterUndoClearsRedo() {
        var history = new History<PersistentMap<String, Integer>>(new PersistentHamtMap<>());
        history.apply(map -> map.plus("a", 1));
        history.apply(map -> map.plus("b", 2));
        history.undo();
        history.apply(map -> map.plus("c", 3));

        assertFalse(history.canRedo());
        assertEquals(Map.of("a", 1, "c", 3), history.current());
        assertEquals(Map.of("a", 1), history.undo());
        assertEquals(Map.of(), history.undo());
        assertThrows(IllegalStateException.class, history::undo);
    }

    @Test
    void oneUndoRevertsAChangeInsideANestedStructure() {
        PersistentList<String> intro = new PersistentLinkedList<String>().plus("A").plus("B");
        PersistentMap<String, PersistentList<String>> doc =
                new PersistentHamtMap<String, PersistentList<String>>().plus("intro", intro);
        var history = new History<>(doc);

        history.apply(d -> d.update("intro", lines -> lines.with(1, "B2")));
        assertEquals(List.of("A", "B2"), history.current().get("intro"));

        history.undo();
        assertEquals(List.of("A", "B"), history.current().get("intro"));
        assertSame(doc, history.current());

        history.redo();
        assertEquals(List.of("A", "B2"), history.current().get("intro"));
    }

    @Test
    void failedChangeLeavesHistoryAsItWas() {
        var history = new History<PersistentList<String>>(new PersistentLinkedList<String>().plus("a"));
        var before = history.current();
        assertThrows(IndexOutOfBoundsException.class, () -> history.apply(list -> list.with(5, "x")));
        assertSame(before, history.current());
        assertFalse(history.canUndo());
    }

    @Test
    void changeThatReturnsTheSameVersionIsNotRecorded() {
        var history = new History<PersistentMap<String, Integer>>(new PersistentHamtMap<>());
        history.apply(map -> map.minus("missing"));
        assertFalse(history.canUndo());
    }

    @Test
    void emptyHistoryHasNothingToUndoOrRedo() {
        var history = new History<>("first");
        assertThrows(IllegalStateException.class, history::undo);
        assertThrows(IllegalStateException.class, history::redo);
        assertThrows(NullPointerException.class, () -> new History<String>(null));
        assertThrows(NullPointerException.class, () -> history.apply(s -> null));
        assertEquals("first", history.current());
    }

    @Test
    void changeRejectedByAnOldVersionKeepsTheHistory() {
        var history = new History<PersistentHashMap<String, Integer>>(new PersistentHashMap<>());
        history.apply(map -> map.plus("a", 1));
        history.undo();
        var before = history.current();

        assertThrows(IllegalStateException.class, () -> history.apply(map -> map.plus("b", 2)));

        assertTrue(history.canRedo());
        assertSame(before, history.current());
        assertEquals(Map.of("a", 1), history.redo());
    }

    @Test
    void listsAcceptANewChangeAfterUndo() {
        List<PersistentList<String>> lists = List.of(new PersistentArray<>(), new PersistentLinkedList<>());
        for (var empty : lists) {
            var history = new History<>(empty.plus("a"));
            var undone = history.apply(list -> list.plus("b"));
            history.undo();

            assertEquals(List.of("a", "c"), history.apply(list -> list.plus("c")));
            assertFalse(history.canRedo());
            assertEquals(List.of("a"), history.undo());
            assertEquals(List.of("a", "b"), undone);
        }
    }

    @Test
    void nestedListCanBeEditedAgainAfterUndo() {
        PersistentList<String> intro = new PersistentLinkedList<String>().plus("A").plus("B");
        PersistentMap<String, PersistentList<String>> doc =
                new PersistentHamtMap<String, PersistentList<String>>().plus("intro", intro);
        var history = new History<>(doc);
        history.apply(d -> d.update("intro", lines -> lines.with(1, "B2")));
        history.undo();

        history.apply(d -> d.update("intro", lines -> lines.with(1, "B3")));

        assertEquals(List.of("A", "B3"), history.current().get("intro"));
        assertEquals(List.of("A", "B"), history.undo().get("intro"));
    }
}
