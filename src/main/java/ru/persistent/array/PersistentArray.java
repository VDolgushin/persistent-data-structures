package ru.persistent.array;

import java.util.AbstractList;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.ListIterator;
import java.util.NoSuchElementException;
import java.util.RandomAccess;
import java.util.function.Predicate;
import java.util.function.UnaryOperator;

/**
 * Fully persistent 32-way sequence tree.
 *
 * <p>Leaves contain up to 32 values. Internal nodes contain up to 32 child
 * nodes and cumulative subtree sizes, allowing indexed lookup. Updates copy
 * only the affected root-to-leaf path. Insertions split full nodes; deletions
 * borrow from or merge with an adjacent sibling when a node underflows.</p>
 */
public final class PersistentArray<E> extends AbstractList<E>
        implements PersistentList<E>, RandomAccess {
    private static final int WIDTH = 32;
    private static final int MIN = WIDTH / 2;

    private static final class Node {
        final boolean leaf;
        final Object[] items;
        /** Cumulative sizes; present only for internal nodes. */
        final int[] cumulative;
        final int size;

        private Node(boolean leaf, Object[] items, int[] cumulative, int size) {
            this.leaf = leaf;
            this.items = items;
            this.cumulative = cumulative;
            this.size = size;
        }

        static Node leaf(Object[] values) {
            return new Node(true, values, null, values.length);
        }

        static Node branch(List<Node> children) {
            if (children.isEmpty()) return null;
            Object[] items = children.toArray();
            int[] cumulative = new int[items.length];
            int total = 0;
            for (int i = 0; i < items.length; i++) {
                total += ((Node) items[i]).size;
                cumulative[i] = total;
            }
            return new Node(false, items, cumulative, total);
        }

        int occupancy() {
            return items.length;
        }
    }

    private record InsertResult(Node left, Node right) {}
    private record RemoveResult(Node node, Object removed) {}

    private final Node root;
    private final int count;
    private final long version;

    public PersistentArray() {
        this(Node.leaf(new Object[0]), 0, 0L);
    }

    private PersistentArray(Node root, int count, long version) {
        this.root = root;
        this.count = count;
        this.version = version;
    }

    @SafeVarargs
    public static <E> PersistentArray<E> of(E... elements) {
        if (elements == null) throw new NullPointerException("elements");
        PersistentArray<E> result = new PersistentArray<>();
        for (E element : elements) {
            result = result.insertAt(result.count, element, 0L);
        }
        return result;
    }

    public long version() {
        return version;
    }

    @Override public int size() {
        return count;
    }

    @SuppressWarnings("unchecked")
    @Override public E get(int index) {
        checkElementIndex(index);
        Node node = root;
        int local = index;
        while (!node.leaf) {
            int child = childForIndex(node, local);
            int before = child == 0 ? 0 : node.cumulative[child - 1];
            local -= before;
            node = (Node) node.items[child];
        }
        return (E) node.items[local];
    }

    @Override public PersistentArray<E> with(int index, E element) {
        checkElementIndex(index);
        return new PersistentArray<>(assoc(root, index, element), count, version + 1);
    }

    @Override public PersistentArray<E> plus(E element) {
        return insertAt(count, element, version + 1);
    }

    @Override public PersistentArray<E> plus(int index, E element) {
        checkPositionIndex(index);
        return insertAt(index, element, version + 1);
    }

    private PersistentArray<E> insertAt(int index, E element, long newVersion) {
        InsertResult inserted = insert(root, index, element);
        Node newRoot = inserted.right == null
                ? inserted.left
                : Node.branch(Arrays.asList(inserted.left, inserted.right));
        return new PersistentArray<>(newRoot, count + 1, newVersion);
    }

    @Override public PersistentArray<E> minus(int index) {
        checkElementIndex(index);
        RemoveResult result = remove(root, index);
        Node newRoot = result.node;
        if (newRoot == null) {
            newRoot = Node.leaf(new Object[0]);
        } else {
            while (!newRoot.leaf && newRoot.items.length == 1) {
                newRoot = (Node) newRoot.items[0];
            }
        }
        return new PersistentArray<>(newRoot, count - 1, version + 1);
    }

    private static Node assoc(Node node, int index, Object value) {
        Object[] copy = node.items.clone();
        if (node.leaf) {
            copy[index] = value;
            return Node.leaf(copy);
        }
        int child = childForIndex(node, index);
        int before = child == 0 ? 0 : node.cumulative[child - 1];
        copy[child] = assoc((Node) node.items[child], index - before, value);
        return branchFrom(copy);
    }

    private static InsertResult insert(Node node, int index, Object value) {
        if (node.leaf) {
            Object[] expanded = new Object[node.items.length + 1];
            System.arraycopy(node.items, 0, expanded, 0, index);
            expanded[index] = value;
            System.arraycopy(node.items, index, expanded, index + 1,
                    node.items.length - index);
            if (expanded.length <= WIDTH) {
                return new InsertResult(Node.leaf(expanded), null);
            }
            int split = expanded.length / 2;
            return new InsertResult(
                    Node.leaf(Arrays.copyOfRange(expanded, 0, split)),
                    Node.leaf(Arrays.copyOfRange(expanded, split, expanded.length)));
        }

        int child = childForInsertion(node, index);
        int before = child == 0 ? 0 : node.cumulative[child - 1];
        InsertResult childResult = insert((Node) node.items[child], index - before, value);

        List<Node> children = new ArrayList<>(node.items.length + 1);
        for (int i = 0; i < node.items.length; i++) {
            if (i == child) {
                children.add(childResult.left);
                if (childResult.right != null) children.add(childResult.right);
            } else {
                children.add((Node) node.items[i]);
            }
        }
        if (children.size() <= WIDTH) {
            return new InsertResult(Node.branch(children), null);
        }
        int split = children.size() / 2;
        return new InsertResult(
                Node.branch(children.subList(0, split)),
                Node.branch(children.subList(split, children.size())));
    }

    private static RemoveResult remove(Node node, int index) {
        if (node.leaf) {
            Object removed = node.items[index];
            Object[] smaller = new Object[node.items.length - 1];
            System.arraycopy(node.items, 0, smaller, 0, index);
            System.arraycopy(node.items, index + 1, smaller, index,
                    node.items.length - index - 1);
            return new RemoveResult(smaller.length == 0 ? null : Node.leaf(smaller), removed);
        }

        int childIndex = childForIndex(node, index);
        int before = childIndex == 0 ? 0 : node.cumulative[childIndex - 1];
        RemoveResult childResult = remove((Node) node.items[childIndex], index - before);

        List<Node> children = new ArrayList<>(node.items.length);
        for (int i = 0; i < node.items.length; i++) {
            if (i == childIndex) {
                if (childResult.node != null) children.add(childResult.node);
            } else {
                children.add((Node) node.items[i]);
            }
        }

        if (children.isEmpty()) return new RemoveResult(null, childResult.removed);
        if (childResult.node != null && children.size() > 1) {
            int changedIndex = Math.min(childIndex, children.size() - 1);
            if (children.get(changedIndex).occupancy() < MIN) {
                rebalance(children, changedIndex);
            }
        }
        return new RemoveResult(Node.branch(children), childResult.removed);
    }

    /**
     * Repairs an underfull child by combining it with a sibling. If the
     * combined contents exceed WIDTH, they are redistributed evenly;
     * otherwise they are merged into one node.
     */
    private static void rebalance(List<Node> siblings, int index) {
        int leftIndex = index > 0 ? index - 1 : index;
        int rightIndex = leftIndex + 1;
        Node left = siblings.get(leftIndex);
        Node right = siblings.get(rightIndex);

        if (left.leaf != right.leaf) {
            throw new IllegalStateException("Tree levels are inconsistent");
        }

        List<Object> combined = new ArrayList<>(left.items.length + right.items.length);
        combined.addAll(Arrays.asList(left.items));
        combined.addAll(Arrays.asList(right.items));

        if (combined.size() <= WIDTH) {
            Node merged = rebuildLike(left, combined);
            siblings.set(leftIndex, merged);
            siblings.remove(rightIndex);
        } else {
            int split = combined.size() / 2;
            Node newLeft = rebuildLike(left, combined.subList(0, split));
            Node newRight = rebuildLike(right, combined.subList(split, combined.size()));
            siblings.set(leftIndex, newLeft);
            siblings.set(rightIndex, newRight);
        }
    }

    private static Node rebuildLike(Node template, List<Object> items) {
        if (template.leaf) {
            return Node.leaf(items.toArray());
        }
        List<Node> children = new ArrayList<>(items.size());
        for (Object item : items) children.add((Node) item);
        return Node.branch(children);
    }

    private static Node branchFrom(Object[] children) {
        List<Node> nodes = new ArrayList<>(children.length);
        for (Object child : children) nodes.add((Node) child);
        return Node.branch(nodes);
    }

    /** Returns the child containing an existing element index. */
    private static int childForIndex(Node node, int index) {
        int low = 0, high = node.cumulative.length - 1;
        while (low < high) {
            int mid = (low + high) >>> 1;
            if (index < node.cumulative[mid]) high = mid;
            else low = mid + 1;
        }
        return low;
    }

    /** Returns the child into which an insertion position belongs. */
    private static int childForInsertion(Node node, int index) {
        if (index == node.size) return node.items.length - 1;
        return childForIndex(node, index);
    }

    private void checkElementIndex(int index) {
        if (index < 0 || index >= count) {
            throw new IndexOutOfBoundsException("Index: " + index + ", size: " + count);
        }
    }

    private void checkPositionIndex(int index) {
        if (index < 0 || index > count) {
            throw new IndexOutOfBoundsException("Index: " + index + ", size: " + count);
        }
    }

    private UnsupportedOperationException readOnly() {
        return new UnsupportedOperationException(
                "PersistentArray is read-only through the List API; use with/plus/minus");
    }

    @Override public ListIterator<E> listIterator(int start) {
        checkPositionIndex(start);
        return new ReadOnlyIterator(start, 0, count);
    }

    @Override public java.util.Iterator<E> iterator() {
        return listIterator(0);
    }

    @Override public List<E> subList(int fromIndex, int toIndex) {
        if (fromIndex < 0 || toIndex > count || fromIndex > toIndex) {
            throw new IndexOutOfBoundsException("Range: " + fromIndex + ".." + toIndex);
        }
        return new ReadOnlySubList(fromIndex, toIndex);
    }

    private final class ReadOnlyIterator implements ListIterator<E> {
        private int cursor;
        private final int from;
        private final int to;

        ReadOnlyIterator(int start, int from, int to) {
            this.cursor = start;
            this.from = from;
            this.to = to;
        }
        public boolean hasNext() { return cursor < to; }
        public E next() {
            if (!hasNext()) throw new NoSuchElementException();
            return get(cursor++);
        }
        public boolean hasPrevious() { return cursor > from; }
        public E previous() {
            if (!hasPrevious()) throw new NoSuchElementException();
            return get(--cursor);
        }
        public int nextIndex() { return cursor - from; }
        public int previousIndex() { return cursor - from - 1; }
        public void remove() { throw readOnly(); }
        public void set(E e) { throw readOnly(); }
        public void add(E e) { throw readOnly(); }
    }

    private final class ReadOnlySubList extends AbstractList<E> implements RandomAccess {
        private final int from;
        private final int to;

        ReadOnlySubList(int from, int to) { this.from = from; this.to = to; }
        @Override public E get(int index) {
            if (index < 0 || index >= size()) throw new IndexOutOfBoundsException(index);
            return PersistentArray.this.get(from + index);
        }
        @Override public int size() { return to - from; }
        @Override public List<E> subList(int fromIndex, int toIndex) {
            if (fromIndex < 0 || toIndex > size() || fromIndex > toIndex) {
                throw new IndexOutOfBoundsException("Range: " + fromIndex + ".." + toIndex);
            }
            return new ReadOnlySubList(from + fromIndex, from + toIndex);
        }
        @Override public ListIterator<E> listIterator(int start) {
            if (start < 0 || start > size()) throw new IndexOutOfBoundsException(start);
            return new ReadOnlyIterator(from + start, from, to);
        }
        @Override public java.util.Iterator<E> iterator() { return listIterator(0); }
        @Override public E set(int i, E e) { throw readOnly(); }
        @Override public void add(int i, E e) { throw readOnly(); }
        @Override public E remove(int i) { throw readOnly(); }
        @Override public boolean add(E e) { throw readOnly(); }
        @Override public boolean addAll(Collection<? extends E> c) { throw readOnly(); }
        @Override public boolean addAll(int i, Collection<? extends E> c) { throw readOnly(); }
        @Override public boolean remove(Object o) { throw readOnly(); }
        @Override public boolean removeAll(Collection<?> c) { throw readOnly(); }
        @Override public boolean retainAll(Collection<?> c) { throw readOnly(); }
        @Override public void clear() { throw readOnly(); }
        @Override public boolean removeIf(Predicate<? super E> p) { throw readOnly(); }
        @Override public void replaceAll(UnaryOperator<E> op) { throw readOnly(); }
        @Override public void sort(Comparator<? super E> c) { throw readOnly(); }
    }

    @Override public boolean add(E e) { throw readOnly(); }
    @Override public void add(int i, E e) { throw readOnly(); }
    @Override public E set(int i, E e) { throw readOnly(); }
    @Override public E remove(int i) { throw readOnly(); }
    @Override public boolean remove(Object o) { throw readOnly(); }
    @Override public boolean addAll(Collection<? extends E> c) { throw readOnly(); }
    @Override public boolean addAll(int i, Collection<? extends E> c) { throw readOnly(); }
    @Override public boolean removeAll(Collection<?> c) { throw readOnly(); }
    @Override public boolean retainAll(Collection<?> c) { throw readOnly(); }
    @Override public void clear() { throw readOnly(); }
    @Override public boolean removeIf(Predicate<? super E> p) { throw readOnly(); }
    @Override public void replaceAll(UnaryOperator<E> op) { throw readOnly(); }
    @Override public void sort(Comparator<? super E> c) { throw readOnly(); }
}
