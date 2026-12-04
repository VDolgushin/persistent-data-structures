package ru.persistent.array;

import java.util.AbstractList;
import java.util.ListIterator;
import java.util.NoSuchElementException;
import java.util.RandomAccess;
import java.util.Collection;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;
import java.util.Comparator;

/**
 * Resizable persistent array implemented using fat-node (fat-field) histories.
 * <p>Instances share an internal storage object. Each instance identifies one
 * logical version of that storage. Earlier versions remain readable after an
 * update, while only the latest version is allowed to create another version.
 * <p>The ordinary mutating methods inherited from {@link java.util.List} are
 * unsupported. Use {@link #with(int, Object)}, {@link #plus(Object)},
 * {@link #plus(int, Object)} and {@link #minus(int)} to obtain new versions.
 * Iterators and sub-list views are read-only as well.
 *
 * @param <E> element type
 */
public final class PersistentArray<E> extends AbstractList<E> implements PersistentList<E>, RandomAccess {
    private final ArrayStorage<E> storage;
    private final long version;

    /** Creates an empty persistent array. */
    public PersistentArray() {
        this(new ArrayStorage<>(8), 0L);
    }

    private PersistentArray(ArrayStorage<E> storage, long version) {
        this.storage = storage;
        this.version = version;
    }

    /**
     * Creates an array containing the supplied elements in their iteration order.
     * The elements themselves are not cloned.
     *
     * @param elements initial elements
     * @param <E> element type
     * @return a new array at version zero
     * @throws NullPointerException if the varargs array itself is {@code null}
     */
    @SafeVarargs
    public static <E> PersistentArray<E> of(E... elements) {
        if (elements == null) {
            throw new NullPointerException("elements");
        }
        ArrayStorage<E> storage = new ArrayStorage<>(Math.max(8, elements.length), elements.length);
        for (int i = 0; i < elements.length; i++) {
            storage.writeCell(i, 0L, elements[i]);
        }
        return new PersistentArray<>(storage, 0L);
    }

    /**
     * Returns this instance's logical version number.
     *
     * @return version number
     */
    public long version() {
        return version;
    }

    /** {@inheritDoc} */
    @Override
    public int size() {
        return storage.sizeAt(version);
    }

    /** {@inheritDoc} */
    @Override
    public E get(int index) {
        checkElementIndex(index);
        return storage.get(index, version);
    }

    /** {@inheritDoc} */
    @Override
    public PersistentArray<E> with(int index, E element) {
        requireLatestVersion();
        checkElementIndex(index);
        long next = storage.beginMutation();
        storage.writeCell(index, next, element);
        storage.finishMutation(next);
        return new PersistentArray<>(storage, next);
    }

    /** {@inheritDoc} */
    @Override
    public PersistentArray<E> plus(E element) {
        requireLatestVersion();
        return plus(size(), element);
    }

    /** {@inheritDoc} */
    @Override
    public PersistentArray<E> plus(int index, E element) {
        requireLatestVersion();
        checkPositionIndex(index);
        int oldSize = size();
        storage.ensureCapacity(oldSize + 1);
        long next = storage.beginMutation();
        for (int i = oldSize; i > index; i--) {
            storage.writeCell(i, next, storage.get(i - 1, version));
        }
        storage.writeCell(index, next, element);
        storage.writeSize(next, oldSize + 1);
        storage.finishMutation(next);
        return new PersistentArray<>(storage, next);
    }

    /** {@inheritDoc} */
    @Override
    public PersistentArray<E> minus(int index) {
        requireLatestVersion();
        checkElementIndex(index);
        int oldSize = size();
        long next = storage.beginMutation();
        for (int i = index; i < oldSize - 1; i++) {
            storage.writeCell(i, next, storage.get(i + 1, version));
        }
        storage.writeCell(oldSize - 1, next, null);
        storage.writeSize(next, oldSize - 1);
        storage.finishMutation(next);
        return new PersistentArray<>(storage, next);
    }

    private void requireLatestVersion() {
        if (version != storage.latestVersion()) {
            throw new IllegalStateException("Only the latest version can be modified");
        }
    }
    private void checkElementIndex(int index) {
        if (index < 0 || index >= size()) {
            throw new IndexOutOfBoundsException("Index: " + index + ", size: " + size());
        }
    }
    private void checkPositionIndex(int index) {
        if (index < 0 || index > size()) {
            throw new IndexOutOfBoundsException("Index: " + index + ", size: " + size());
        }
    }

    // Standard List mutation methods are deliberately unsupported.
    @Override
    public boolean add(E e) {
        throw readOnly();
    }

    @Override
    public void add(int index, E element) {
        throw readOnly();
    }

    @Override
    public E set(int index, E element) {
        throw readOnly();
    }

    @Override
    public E remove(int index) {
        throw readOnly();
    }

    @Override
    public boolean remove(Object o) {
        throw readOnly();
    }

    @Override
    public boolean addAll(Collection<? extends E> c) {
        throw readOnly();
    }

    @Override
    public boolean addAll(int index, Collection<? extends E> c) {
        throw readOnly();
    }

    @Override
    public boolean removeAll(Collection<?> c) {
        throw readOnly();
    }

    @Override
    public boolean retainAll(Collection<?> c) {
        throw readOnly();
    }

    @Override
    public void clear() {
        throw readOnly();
    }

    @Override
    public boolean removeIf(Predicate<? super E> filter) {
        throw readOnly();
    }

    @Override
    public void replaceAll(UnaryOperator<E> operator) {
        throw readOnly();
    }

    @Override
    public void sort(Comparator<? super E> c) {
        throw readOnly();
    }

    @Override
    public ListIterator<E> listIterator(int start) {
        if (start < 0 || start > size()) throw new IndexOutOfBoundsException("Index: " + start);
        return new ReadOnlyIterator(start);
    }

    @Override
    public java.util.Iterator<E> iterator() {
        return listIterator(0);
    }

    @Override
    public java.util.List<E> subList(int fromIndex, int toIndex) {
        if (fromIndex < 0 || toIndex > size() || fromIndex > toIndex) {
            throw new IndexOutOfBoundsException("Range: " + fromIndex + ".." + toIndex);
        }
        return new ReadOnlySubList(fromIndex, toIndex);
    }

    private UnsupportedOperationException readOnly() {
        return new UnsupportedOperationException("PersistentArray is read-only through the List API; use with/plus/minus");
    }

    private final class ReadOnlyIterator implements ListIterator<E> {
        private int cursor;

        ReadOnlyIterator(int start) {
            cursor = start;
        }

        @Override
        public boolean hasNext() {
            return cursor < size();
        }

        @Override
        public E next() {
            if (!hasNext()) {
                throw new NoSuchElementException();
            }
            return get(cursor++);
        }

        @Override
        public boolean hasPrevious() {
            return cursor > 0;
        }

        @Override
        public E previous() {
            if (!hasPrevious()){
                throw new NoSuchElementException();
            }
            return get(--cursor);
        }

        @Override
        public int nextIndex() {
            return cursor;
        }

        @Override
        public int previousIndex() {
            return cursor - 1;
        }

        @Override
        public void remove() {
            throw readOnly();
        }

        @Override
        public void set(E e) {
            throw readOnly();
        }

        @Override
        public void add(E e) {
            throw readOnly();
        }
    }

    private final class ReadOnlySubList extends AbstractList<E> implements RandomAccess {
        private final int from;
        private final int to;

        ReadOnlySubList(int from, int to) {
            this.from = from;
            this.to = to;
        }

        /** {@inheritDoc} */
        @Override
        public E get(int index) {
            if (index < 0 || index >= size()){
                throw new IndexOutOfBoundsException(index);
            }
            return PersistentArray.this.get(from + index);
        }

        @Override
        public java.util.List<E> subList(int fromIndex, int toIndex) {
            if (fromIndex < 0 || toIndex > size() || fromIndex > toIndex) {
                throw new IndexOutOfBoundsException("Range: " + fromIndex + ".." + toIndex);
            }
            return new ReadOnlySubList(from + fromIndex, from + toIndex);
        }

        @Override
        public ListIterator<E> listIterator(int start) {
            if (start < 0 || start > size()) throw new IndexOutOfBoundsException("Index: " + start);
            return new ReadOnlyIterator(from + start);
        }

        @Override
        public java.util.Iterator<E> iterator() {
            return listIterator(0);
        }

        private final class ReadOnlyIterator implements ListIterator<E> {
            private int cursor;

            ReadOnlyIterator(int start) {
                cursor = start;
            }

            @Override
            public boolean hasNext() {
                return cursor < size();
            }

            @Override
            public E next() {
                if (!hasNext()) {
                    throw new NoSuchElementException();
                }
                return get(cursor++);
            }

            @Override
            public boolean hasPrevious() {
                return cursor > 0;
            }

            @Override
            public E previous() {
                if (!hasPrevious()){
                    throw new NoSuchElementException();
                }
                return get(--cursor);
            }

            @Override
            public int nextIndex() {
                return cursor;
            }

            @Override
            public int previousIndex() {
                return cursor - 1;
            }

            @Override
            public void remove() {
                throw readOnly();
            }

            @Override
            public void set(E e) {
                throw readOnly();
            }

            @Override
            public void add(E e) {
                throw readOnly();
            }
        }

        @Override
        public int size() {
            return to - from;
        }

        @Override
        public E set(int index, E element) {
            throw readOnly();
        }

        @Override
        public void add(int index, E element) {
            throw readOnly();
        }

        @Override
        public E remove(int index) {
            throw readOnly();
        }

        @Override
        public boolean add(E e) {
            throw readOnly();
        }

        @Override
        public boolean addAll(Collection<? extends E> c) {
            throw readOnly();
        }

        @Override
        public boolean addAll(int index, Collection<? extends E> c) {
            throw readOnly();
        }

        @Override
        public boolean remove(Object o) {
            throw readOnly();
        }

        @Override
        public boolean removeAll(Collection<?> c) {
            throw readOnly();
        }

        @Override
        public boolean retainAll(Collection<?> c) {
            throw readOnly();
        }

        @Override
        public void clear() {
            throw readOnly();
        }

        @Override
        public boolean removeIf(Predicate<? super E> filter) {
            throw readOnly();
        }

        @Override
        public void replaceAll(UnaryOperator<E> operator) {
            throw readOnly();
        }

        @Override
        public void sort(Comparator<? super E> c) {
            throw readOnly();
        }
    }
}
