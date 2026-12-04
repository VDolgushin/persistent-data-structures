package ru.persistent.list;

import ru.persistent.array.PersistentList;
import ru.persistent.internal.FatField;

import java.util.AbstractList;
import java.util.Objects;

/**
 * A partially persistent doubly linked list with zero-based indices.
 * Each update to the latest version returns a new list. All earlier versions
 * retain their contents. Elements may be {@code null}.
 * <p>Indexed access walks from the nearer end. Once the node is located, an
 * update writes a constant number of fields. Reading a field with {@code m}
 * recorded values takes O(log(m + 1)) time.
 *
 * @param <E> element type
 */
public final class PersistentLinkedList<E> extends AbstractList<E> implements PersistentList<E> {
    private static final class Node<E> {
        final FatField<E> value;
        final FatField<Node<E>> prev;
        final FatField<Node<E>> next;

        Node(long version, E element, Node<E> left, Node<E> right) {
            value = new FatField<>(version, element);
            prev = new FatField<>(version, left);
            next = new FatField<>(version, right);
        }
    }

    private static final class Storage<E> {
        final FatField<Node<E>> head = new FatField<>(0, null);
        final FatField<Node<E>> tail = new FatField<>(0, null);
        final FatField<Integer> size = new FatField<>(0, 0);
        long latest;
    }

    private final Storage<E> storage;
    private final long version;

    /** Creates an empty list with its own version history. */
    public PersistentLinkedList() {
        this(new Storage<>(), 0);
    }

    private PersistentLinkedList(Storage<E> storage, long version) {
        this.storage = storage;
        this.version = version;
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
        requireLatestVersion();
        Node<E> node = nodeAt(index);
        long nextVersion = version + 1;
        node.value.write(nextVersion, element);
        return publish(nextVersion);
    }

    @Override public PersistentLinkedList<E> plus(E element) {
        return plus(size(), element);
    }

    @Override public PersistentLinkedList<E> plus(int index, E element) {
        requireLatestVersion();
        int size = size();
        checkPositionIndex(index, size);
        Node<E> right = index == size ? null : nodeAt(index);
        Node<E> left = right == null ? storage.tail.read(version) : right.prev.read(version);
        long nextVersion = version + 1;
        Node<E> inserted = new Node<>(nextVersion, element, left, right);
        (left == null ? storage.head : left.next).write(nextVersion, inserted);
        (right == null ? storage.tail : right.prev).write(nextVersion, inserted);
        storage.size.write(nextVersion, size + 1);
        return publish(nextVersion);
    }

    @Override public PersistentLinkedList<E> minus(int index) {
        requireLatestVersion();
        Node<E> removed = nodeAt(index);
        Node<E> left = removed.prev.read(version);
        Node<E> right = removed.next.read(version);
        long nextVersion = version + 1;
        (left == null ? storage.head : left.next).write(nextVersion, right);
        (right == null ? storage.tail : right.prev).write(nextVersion, left);
        storage.size.write(nextVersion, size() - 1);
        return publish(nextVersion);
    }

    private static void checkPositionIndex(int index, int size) {
        if (index < 0 || index > size) {
            throw new IndexOutOfBoundsException("Index: " + index + ", size: " + size);
        }
    }

    private void requireLatestVersion() {
        if (version != storage.latest) {
            throw new IllegalStateException("Only the latest version can be modified");
        }
    }

    private PersistentLinkedList<E> publish(long nextVersion) {
        storage.latest = nextVersion;
        return new PersistentLinkedList<>(storage, nextVersion);
    }
}
