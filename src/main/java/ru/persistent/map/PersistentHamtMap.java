package ru.persistent.map;

import java.util.Iterator;
import java.util.NoSuchElementException;
import java.util.Objects;

/**
 * A fully persistent map built as a hash array mapped trie (HAMT).
 * <p>The 32-bit hash of a key is read five bits at a time. Each group of five
 * bits picks one of 32 branches of a trie node. A node keeps only the branches
 * that exist: a 32-bit bitmap marks them, and a compact array holds them in
 * bit order. An update copies only the nodes on the path from the root to the
 * changed entry (path copying) and shares all other nodes with the previous
 * version. Therefore any version, not only the latest, can be updated, and an
 * old version never changes.
 * <p>Lookup, insertion and removal visit at most seven trie levels plus one
 * collision node, independently of how many versions exist. Keys and values
 * may be {@code null}. Standard mutating {@code Map} methods throw
 * {@link UnsupportedOperationException}.
 *
 * @param <K> key type
 * @param <V> value type
 */
public final class PersistentHamtMap<K, V> extends ReadOnlyMap<K, V> implements PersistentMap<K, V> {
    /** Bits of the hash consumed by one trie level. */
    private static final int BITS = 5;
    /** Selects the lowest five bits: a number from 0 to 31. */
    private static final int MASK = (1 << BITS) - 1;
    /** Seven bitmap levels (shifts 0, 5, ..., 30) and one collision node. */
    private static final int MAX_DEPTH = 8;
    private static final BitmapNode EMPTY = new BitmapNode(0, new Object[0]);

    /** One key-value pair together with the spread hash of its key. */
    private static final class Leaf {
        final int hash;
        final Object key;
        final Object value;

        Leaf(int hash, Object key, Object value) {
            this.hash = hash;
            this.key = key;
            this.value = value;
        }

        boolean matches(int hash, Object key) {
            return this.hash == hash && Objects.equals(key, this.key);
        }
    }

    /** A trie node. Every slot holds either a {@link Leaf} or a child {@link Node}. */
    private abstract static class Node {
        final Object[] slots;

        Node(Object[] slots) {
            this.slots = slots;
        }

        /** Returns the leaf with this key, or {@code null}. */
        abstract Leaf find(int hash, Object key, int shift);

        /** Returns a copy of this node with the leaf added or its value replaced. */
        abstract Node plus(Leaf leaf, int shift);

        /**
         * Returns this node if the key is absent; otherwise a copy without the key.
         * The copy may be {@code null} (nothing left) or a single {@link Leaf}
         * that the parent stores in place of this node.
         */
        abstract Object minus(int hash, Object key, int shift);
    }

    /** A node with up to 32 branches selected by five bits of the hash. */
    private static final class BitmapNode extends Node {
        final int bitmap;

        BitmapNode(int bitmap, Object[] slots) {
            super(slots);
            this.bitmap = bitmap;
        }

        /** Position of the slot for {@code bit}: the number of set bits below it. */
        int index(int bit) {
            return Integer.bitCount(bitmap & (bit - 1));
        }

        @Override
        Leaf find(int hash, Object key, int shift) {
            int bit = bit(hash, shift);
            if ((bitmap & bit) == 0) {
                return null;
            }
            Object slot = slots[index(bit)];
            if (slot instanceof Node child) {
                return child.find(hash, key, shift + BITS);
            }
            Leaf leaf = (Leaf) slot;
            return leaf.matches(hash, key) ? leaf : null;
        }

        @Override
        Node plus(Leaf leaf, int shift) {
            int bit = bit(leaf.hash, shift);
            int i = index(bit);
            if ((bitmap & bit) == 0) {
                return new BitmapNode(bitmap | bit, insert(slots, i, leaf));
            }
            Object slot = slots[i];
            Object replacement;
            if (slot instanceof Node child) {
                replacement = child.plus(leaf, shift + BITS);
            } else {
                Leaf old = (Leaf) slot;
                replacement = old.matches(leaf.hash, leaf.key)
                        ? new Leaf(old.hash, old.key, leaf.value)
                        : split(old, leaf, shift + BITS);
            }
            return new BitmapNode(bitmap, replace(slots, i, replacement));
        }

        @Override
        Object minus(int hash, Object key, int shift) {
            int bit = bit(hash, shift);
            if ((bitmap & bit) == 0) {
                return this;
            }
            int i = index(bit);
            Object slot = slots[i];
            Object replacement;
            if (slot instanceof Node child) {
                replacement = child.minus(hash, key, shift + BITS);
                if (replacement == child) {
                    return this;
                }
            } else if (((Leaf) slot).matches(hash, key)) {
                replacement = null;
            } else {
                return this;
            }
            if (replacement == null) {
                if (slots.length == 1) {
                    return null;
                }
                Object[] rest = remove(slots, i);
                if (shift > 0 && rest.length == 1 && rest[0] instanceof Leaf only) {
                    return only;
                }
                return new BitmapNode(bitmap & ~bit, rest);
            }
            if (shift > 0 && slots.length == 1 && replacement instanceof Leaf only) {
                return only;
            }
            return new BitmapNode(bitmap, replace(slots, i, replacement));
        }
    }

    /** Leaves whose keys are different but whose 32-bit hashes are equal. */
    private static final class CollisionNode extends Node {
        final int hash;

        CollisionNode(int hash, Object[] leaves) {
            super(leaves);
            this.hash = hash;
        }

        int indexOf(Object key) {
            for (int i = 0; i < slots.length; i++) {
                if (Objects.equals(key, ((Leaf) slots[i]).key)) {
                    return i;
                }
            }
            return -1;
        }

        @Override
        Leaf find(int hash, Object key, int shift) {
            if (hash != this.hash) {
                return null;
            }
            int i = indexOf(key);
            return i < 0 ? null : (Leaf) slots[i];
        }

        @Override
        Node plus(Leaf leaf, int shift) {
            if (leaf.hash != hash) {
                // Same branch so far, but a different hash: put this node under
                // a bitmap node of the same level and add the leaf there.
                return new BitmapNode(bit(hash, shift), new Object[] {this}).plus(leaf, shift);
            }
            int i = indexOf(leaf.key);
            if (i < 0) {
                return new CollisionNode(hash, insert(slots, slots.length, leaf));
            }
            Leaf old = (Leaf) slots[i];
            return new CollisionNode(hash, replace(slots, i, new Leaf(hash, old.key, leaf.value)));
        }

        @Override
        Object minus(int hash, Object key, int shift) {
            int i = hash == this.hash ? indexOf(key) : -1;
            if (i < 0) {
                return this;
            }
            Object[] rest = remove(slots, i);
            return rest.length == 1 ? rest[0] : new CollisionNode(hash, rest);
        }
    }

    /** One bit out of 32: the branch that five bits of the hash select at this level. */
    private static int bit(int hash, int shift) {
        return 1 << ((hash >>> shift) & MASK);
    }

    /** Builds the smallest subtree that holds two leaves with different keys. */
    private static Node split(Leaf a, Leaf b, int shift) {
        if (a.hash == b.hash) {
            return new CollisionNode(a.hash, new Object[] {a, b});
        }
        int bitA = bit(a.hash, shift);
        int bitB = bit(b.hash, shift);
        if (bitA == bitB) {
            return new BitmapNode(bitA, new Object[] {split(a, b, shift + BITS)});
        }
        Object[] pair = Integer.compareUnsigned(bitA, bitB) < 0
                ? new Object[] {a, b}
                : new Object[] {b, a};
        return new BitmapNode(bitA | bitB, pair);
    }

    private static Object[] insert(Object[] array, int i, Object value) {
        Object[] copy = new Object[array.length + 1];
        System.arraycopy(array, 0, copy, 0, i);
        copy[i] = value;
        System.arraycopy(array, i, copy, i + 1, array.length - i);
        return copy;
    }

    private static Object[] replace(Object[] array, int i, Object value) {
        Object[] copy = array.clone();
        copy[i] = value;
        return copy;
    }

    private static Object[] remove(Object[] array, int i) {
        Object[] copy = new Object[array.length - 1];
        System.arraycopy(array, 0, copy, 0, i);
        System.arraycopy(array, i + 1, copy, i, array.length - i - 1);
        return copy;
    }

    private static int hash(Object key) {
        int h = Objects.hashCode(key);
        return h ^ (h >>> 16);
    }

    private final BitmapNode root;
    private final int size;

    /** Creates an empty map. */
    public PersistentHamtMap() {
        this(EMPTY, 0);
    }

    private PersistentHamtMap(BitmapNode root, int size) {
        this.root = root;
        this.size = size;
    }

    private Leaf find(Object key) {
        return root.find(hash(key), key, 0);
    }

    @Override
    public int size() {
        return size;
    }

    @Override
    public boolean containsKey(Object key) {
        return find(key) != null;
    }

    @Override
    @SuppressWarnings("unchecked")
    public V get(Object key) {
        Leaf leaf = find(key);
        return leaf == null ? null : (V) leaf.value;
    }

    /**
     * {@inheritDoc}
     * <p>Any version may be updated: this map never throws {@link IllegalStateException}.
     */
    @Override
    public PersistentHamtMap<K, V> plus(K key, V value) {
        int h = hash(key);
        boolean present = root.find(h, key, 0) != null;
        Node newRoot = root.plus(new Leaf(h, key, value), 0);
        return new PersistentHamtMap<>((BitmapNode) newRoot, present ? size : size + 1);
    }

    /**
     * {@inheritDoc}
     * <p>Any version may be updated: this map never throws {@link IllegalStateException}.
     */
    @Override
    public PersistentHamtMap<K, V> minus(K key) {
        int h = hash(key);
        Object newRoot = root.minus(h, key, 0);
        if (newRoot == root) {
            return this;
        }
        return new PersistentHamtMap<>(newRoot == null ? EMPTY : (BitmapNode) newRoot, size - 1);
    }

    @Override
    Iterator<Entry<K, V>> entryIterator() {
        return new EntryIterator();
    }

    /** Depth-first walk over the trie with an explicit stack of node slot arrays. */
    private final class EntryIterator implements Iterator<Entry<K, V>> {
        private final Object[][] path = new Object[MAX_DEPTH][];
        private final int[] positions = new int[MAX_DEPTH];
        private int depth;
        private Leaf next;

        EntryIterator() {
            path[0] = root.slots;
            depth = 1;
            next = advance();
        }

        private Leaf advance() {
            while (depth > 0) {
                int top = depth - 1;
                if (positions[top] == path[top].length) {
                    depth--;
                    continue;
                }
                Object slot = path[top][positions[top]++];
                if (slot instanceof Leaf leaf) {
                    return leaf;
                }
                path[depth] = ((Node) slot).slots;
                positions[depth] = 0;
                depth++;
            }
            return null;
        }

        @Override
        public boolean hasNext() {
            return next != null;
        }

        @Override
        @SuppressWarnings("unchecked")
        public Entry<K, V> next() {
            if (next == null) {
                throw new NoSuchElementException();
            }
            Leaf leaf = next;
            next = advance();
            return new SimpleImmutableEntry<>((K) leaf.key, (V) leaf.value);
        }
    }
}
