package ru.persistent.list;

import org.junit.jupiter.api.Test;
import ru.persistent.array.PersistentList;

import java.util.ArrayList;
import java.util.List;
import java.util.NoSuchElementException;

import static org.junit.jupiter.api.Assertions.*;

class PersistentLinkedListTest {
    @Test
    void keepsNeighboursAcrossEdits() {
        PersistentList<String> empty = new PersistentLinkedList<>();
        var ac = empty.plus("A").plus("C");
        var abc = ac.plus(1, "B");
        var result = abc.minus(1).with(1, "D");

        assertEquals(List.of(), empty);
        assertEquals(List.of("A", "C"), ac);
        assertEquals(List.of("A", "B", "C"), abc);
        assertEquals(List.of("A", "D"), result);
        assertEquals(List.of("B", "C"), abc.minus(0));
        assertThrows(IndexOutOfBoundsException.class, () -> result.plus(3, "E"));
        assertEquals(List.of("D"), result.minus(0));
    }

    @Test
    void removesOnlyNodeContainingNull() {
        var one = new PersistentLinkedList<String>().plus(null);
        assertNull(one.get(0));
        assertTrue(one.minus(0).isEmpty());
        assertEquals(1, one.size());
    }

    @Test
    void indexedReadsCrossTheMidpointInEachVersion() {
        var old = new PersistentLinkedList<Integer>().plus(0).plus(1).plus(2).plus(3).plus(4);
        var edited = old.with(2, 20).minus(0).plus(5);
        var expected = List.of(1, 20, 3, 4, 5);
        for (int i = 0; i < old.size(); i++) {
            assertEquals(i, old.get(i));
            assertEquals(expected.get(i), edited.get(i));
        }
    }

    @Test
    void oldVersionsCanCreateIndependentBranches() {
        var base = new PersistentLinkedList<Integer>().plus(1).plus(2).plus(3);
        var firstBranch = base.with(2, 30);
        var secondBranch = base.with(2, 300);
        var thirdBranch = base.with(0, 10);
        var insertedBranch = base.plus(1, 99);
        var removedBranch = base.minus(1);

        assertEquals(List.of(1, 2, 3), base);
        assertEquals(List.of(1, 2, 30), firstBranch);
        assertEquals(List.of(1, 2, 300), secondBranch);
        assertEquals(List.of(10, 2, 3), thirdBranch);
        assertEquals(List.of(1, 99, 2, 3), insertedBranch);
        assertEquals(List.of(1, 3), removedBranch);

        // A branch can itself be edited without changing its parent or siblings.
        var nestedBranch = firstBranch.with(0, 11);
        assertEquals(List.of(11, 2, 30), nestedBranch);
        assertEquals(List.of(1, 2, 30), firstBranch);
        assertEquals(List.of(1, 2, 300), secondBranch);
        assertEquals(List.of(10, 2, 3), thirdBranch);
    }

    @Test
    void reverseTraversalFollowsBothSidesOfAnInteriorEdit() {
        var ends = new PersistentLinkedList<Integer>().plus(1).plus(4);
        var inserted = ends.plus(1, 3).plus(1, 2);
        var removed = inserted.minus(2);
        assertEquals(List.of(4, 1), backward(ends));
        assertEquals(List.of(4, 3, 2, 1), backward(inserted));
        assertEquals(List.of(4, 2, 1), backward(removed));
        var middle = removed.listIterator(2);
        assertEquals(2, middle.previous());
        assertEquals(2, middle.next());
        assertEquals(4, middle.next());
    }

    private static <E> List<E> backward(List<E> list) {
        var result = new ArrayList<E>();
        var cursor = list.listIterator(list.size());
        while (cursor.hasPrevious()) {
            result.add(cursor.previous());
        }
        return result;
    }

    @Test
    void removingTheLastNodeAllowsBuildingFromEitherEndAgain() {
        var original = new PersistentLinkedList<Integer>().plus(1).plus(2);
        var empty = original.minus(1).minus(0);
        var rebuilt = empty.plus(0, 3).plus(0, 2).plus(4);
        assertEquals(List.of(1, 2), original);
        assertTrue(empty.isEmpty());
        assertFalse(empty.listIterator(0).hasPrevious());
        assertEquals(List.of(2, 3, 4), rebuilt);
        assertEquals(List.of(4, 3, 2), backward(rebuilt));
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
