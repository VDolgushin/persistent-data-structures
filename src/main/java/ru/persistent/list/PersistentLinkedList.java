package ru.persistent.list;

import ru.persistent.array.PersistentList;
import ru.persistent.internal.BranchField;
import ru.persistent.internal.VersionTimeline;

import java.util.AbstractList;
import java.util.Collection;
import java.util.Collections;
import java.util.Comparator;
import java.util.Iterator;
import java.util.List;
import java.util.ListIterator;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;

/**
 * A fully persistent doubly linked list with zero-based indices.
 * Each update from any retained version returns a new branch. All earlier versions
 * retain their contents. Elements may be {@code null}.
 * <p>Indexed access walks from the nearer end. Once the node is located, an
 * update writes a constant number of fields. Reading a field with {@code m}
 * recorded values takes O(log m) time; a branch write takes O(log m) time as well. Iterators follow one link at each
 * step and retain the version on which they were created. Standard list,
 * iterator and sub-list mutation methods throw {@link UnsupportedOperationException}.
 *
 * @param <E> element type
 */
public final class PersistentLinkedList<E> extends AbstractList<E> implements PersistentList<E> {
    private static final class Node<E> {
        final BranchField<E> value;
        final BranchField<Node<E>> prev;
        final BranchField<Node<E>> next;

        Node(VersionTimeline.Version version, E element, Node<E> left, Node<E> right) {
            value = new BranchField<>(version, element);
            prev = new BranchField<>(version, left);
            next = new BranchField<>(version, right);
        }
    }

    private static final class Storage<E> {
        final VersionTimeline timeline = new VersionTimeline();
        final BranchField<Node<E>> head = new BranchField<>(timeline.root(), null);
        final BranchField<Node<E>> tail = new BranchField<>(timeline.root(), null);
        final BranchField<Integer> size = new BranchField<>(timeline.root(), 0);
    }

    private final Storage<E> storage;
    private final VersionTimeline.Version version;

    /** Creates an empty list with its own version history. */
    public PersistentLinkedList() {
        this(new Storage<>(), null);
    }

    private PersistentLinkedList(Storage<E> storage, VersionTimeline.Version version) {
        this.storage = storage;
        this.version = version == null ? storage.timeline.root() : version;
    }

    @Override public int size() {
        return storage.size.read(version);
    }

    @Override public E get(int index) {
        return nodeAt(index).value.read(version);
    }

    private Node<E> nodeAt(int index) {
        int size = size();
        Objects.checkIndex(index, size);
        if (index < size / 2) {
            Node<E> node = storage.head.read(version);
            for (int i = 0; i < index; i++) {
                node = node.next.read(version);
            }
            return node;
        }
        Node<E> node = storage.tail.read(version);
        for (int i = size - 1; i > index; i--) {
            node = node.prev.read(version);
        }
        return node;
    }

    @Override public PersistentLinkedList<E> with(int index, E element) {
        Node<E> node = nodeAt(index);
        VersionTimeline.Version nextVersion = storage.timeline.child(version);
        node.value.write(version, nextVersion, element);
        return new PersistentLinkedList<>(storage, nextVersion);
    }

    @Override public PersistentLinkedList<E> plus(E element) {
        return plus(size(), element);
    }

    @Override public PersistentLinkedList<E> plus(int index, E element) {
        int currentSize = size();
        checkPositionIndex(index, currentSize);
        Node<E> right = index == currentSize ? null : nodeAt(index);
        Node<E> left = right == null ? storage.tail.read(version) : right.prev.read(version);

        VersionTimeline.Version nextVersion = storage.timeline.child(version);
        Node<E> inserted = new Node<>(nextVersion, element, left, right);
        if (left == null) {
            storage.head.write(version, nextVersion, inserted);
        } else {
            left.next.write(version, nextVersion, inserted);
        }
        if (right == null) {
            storage.tail.write(version, nextVersion, inserted);
        } else {
            right.prev.write(version, nextVersion, inserted);
        }
        storage.size.write(version, nextVersion, currentSize + 1);
        return new PersistentLinkedList<>(storage, nextVersion);
    }

    @Override public PersistentLinkedList<E> minus(int index) {
        Node<E> removed = nodeAt(index);
        Node<E> left = removed.prev.read(version);
        Node<E> right = removed.next.read(version);
        VersionTimeline.Version nextVersion = storage.timeline.child(version);

        if (left == null) {
            storage.head.write(version, nextVersion, right);
        } else {
            left.next.write(version, nextVersion, right);
        }
        if (right == null) {
            storage.tail.write(version, nextVersion, left);
        } else {
            right.prev.write(version, nextVersion, left);
        }
        storage.size.write(version, nextVersion, size() - 1);
        return new PersistentLinkedList<>(storage, nextVersion);
    }

    private static void checkPositionIndex(int index, int size) {
        if (index < 0 || index > size) {
            throw new IndexOutOfBoundsException("Index: " + index + ", size: " + size);
        }
    }

    @Override public Iterator<E> iterator() {
        return listIterator(0);
    }

    @Override public ListIterator<E> listIterator(int start) {
        int size = size();
        checkPositionIndex(start, size);
        return new Cursor(start, size);
    }

    private final class Cursor implements ListIterator<E> {
        private final int size;
        private int index;
        private Node<E> right;

        Cursor(int start, int size) {
            this.size = size;
            index = start;
            right = start == size ? null : nodeAt(start);
        }

        @Override public boolean hasNext() {
            return index < size;
        }

        @Override public E next() {
            if (!hasNext()) {
                throw new NoSuchElementException();
            }
            Node<E> node = right;
            right = node.next.read(version);
            index++;
            return node.value.read(version);
        }

        @Override public boolean hasPrevious() {
            return index > 0;
        }

        @Override public E previous() {
            if (!hasPrevious()) {
                throw new NoSuchElementException();
            }
            right = right == null ? storage.tail.read(version) : right.prev.read(version);
            index--;
            return right.value.read(version);
        }

        @Override public int nextIndex() {
            return index;
        }

        @Override public int previousIndex() {
            return index - 1;
        }

        @Override public void remove() {
            throw readOnly();
        }

        @Override public void set(E element) {
            throw readOnly();
        }

        @Override public void add(E element) {
            throw readOnly();
        }
    }

    @Override public List<E> subList(int fromIndex, int toIndex) {
        return Collections.unmodifiableList(super.subList(fromIndex, toIndex));
    }

    @Override public boolean add(E element) {
        throw readOnly();
    }

    @Override public void add(int index, E element) {
        throw readOnly();
    }

    @Override public boolean addAll(Collection<? extends E> elements) {
        throw readOnly();
    }

    @Override public boolean addAll(int index, Collection<? extends E> elements) {
        throw readOnly();
    }

    @Override public E set(int index, E element) {
        throw readOnly();
    }

    @Override public E remove(int index) {
        throw readOnly();
    }

    @Override public boolean remove(Object element) {
        throw readOnly();
    }

    @Override public boolean removeAll(Collection<?> elements) {
        throw readOnly();
    }

    @Override public boolean retainAll(Collection<?> elements) {
        throw readOnly();
    }

    @Override public void clear() {
        throw readOnly();
    }

    @Override public boolean removeIf(Predicate<? super E> filter) {
        throw readOnly();
    }

    @Override public void replaceAll(UnaryOperator<E> operator) {
        throw readOnly();
    }

    @Override public void sort(Comparator<? super E> comparator) {
        throw readOnly();
    }

    private static UnsupportedOperationException readOnly() {
        return new UnsupportedOperationException("Use with, plus or minus to create a new list version");
    }
}
