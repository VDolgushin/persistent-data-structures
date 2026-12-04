package ru.persistent.map;

import java.util.AbstractMap;
import java.util.AbstractSet;
import java.util.Collection;
import java.util.Collections;
import java.util.Iterator;
import java.util.Map;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.Set;
import java.util.function.BiFunction;
import java.util.function.Function;

import ru.persistent.internal.FatField;

/**
 * A persistent hash table with separate chaining. Lookups examine one bucket and
 * visit as many nodes as needed to find the key. An iterator visits each bucket
 * and each entry once. Inserting a new key above 75% occupancy doubles the table
 * and copies each live entry once, using its stored hash. Reading a field with m revisions takes O(log m) time.
 *
 * @param <K> key type
 * @param <V> value type
 */
public final class PersistentHashMap<K, V> extends AbstractMap<K, V> implements PersistentMap<K, V> {
    private static final class Node<K, V> {
        final K key;
        final int hash;
        final FatField<V> value;
        final FatField<Node<K, V>> next;

        Node(K key, int hash, V value, long version, Node<K, V> next) {
            this.key = key;
            this.hash = hash;
            this.value = new FatField<>(version, value);
            this.next = new FatField<>(version, next);
        }
    }

    private static final class Table<K, V> {
        final FatField<Node<K, V>>[] buckets;

        @SuppressWarnings("unchecked")
        Table(Node<K, V>[] heads, long version) {
            buckets = (FatField<Node<K, V>>[]) new FatField<?>[heads.length];
            for (int i = 0; i < heads.length; i++) {
                buckets[i] = new FatField<>(version, heads[i]);
            }
        }

        FatField<Node<K, V>> bucket(int hash) {
            return buckets[hash & (buckets.length - 1)];
        }
    }

    @SuppressWarnings("unchecked")
    private static <K, V> Node<K, V>[] newHeads(int capacity) {
        return (Node<K, V>[]) new Node<?, ?>[capacity];
    }

    private static final class Storage<K, V> {
        final FatField<Table<K, V>> table = new FatField<>(0, new Table<>(newHeads(8), 0));
        final FatField<Integer> size = new FatField<>(0, 0);
        long latest;
    }

    private final Storage<K, V> storage;
    private final long version;

    /** Creates the empty first version of an independent map. */
    public PersistentHashMap() {
        this(new Storage<>(), 0);
    }

    private PersistentHashMap(Storage<K, V> storage, long version) {
        this.storage = storage;
        this.version = version;
    }

    private static int hash(Object key) {
        int h = Objects.hashCode(key);
        return h ^ (h >>> 16);
    }

    // Return the link to the matching node, or the null link at the end of the chain.
    private FatField<Node<K, V>> findLink(FatField<Node<K, V>> link, Object key, int hash) {
        Node<K, V> node = link.read(version);
        while (node != null && !(node.hash == hash && Objects.equals(key, node.key))) {
            link = node.next;
            node = link.read(version);
        }
        return link;
    }

    private Node<K, V> find(Object key) {
        int hash = hash(key);
        return findLink(storage.table.read(version).bucket(hash), key, hash).read(version);
    }

    private void requireLatest() {
        if (version != storage.latest) {
            throw new IllegalStateException("Only the latest map version can be updated");
        }
    }

    private PersistentHashMap<K, V> publish(long nextVersion) {
        storage.latest = nextVersion;
        return new PersistentHashMap<>(storage, nextVersion);
    }

    int capacity() {
        return storage.table.read(version).buckets.length;
    }

    @Override
    public int size() {
        return storage.size.read(version);
    }

    @Override
    public boolean containsKey(Object key) {
        return find(key) != null;
    }

    @Override
    public V get(Object key) {
        Node<K, V> node = find(key);
        return node == null ? null : node.value.read(version);
    }

    @Override
    public PersistentHashMap<K, V> plus(K key, V value) {
        requireLatest();
        int hash = hash(key);
        Table<K, V> table = storage.table.read(version);
        FatField<Node<K, V>> bucket = table.bucket(hash);
        Node<K, V> found = findLink(bucket, key, hash).read(version);
        requireLatest(); // A key's hashCode or equals may have updated this family.
        long v = version + 1;
        if (found != null) {
            found.value.write(v, value);
        } else {
            int nextSize = Math.incrementExact(size());
            if (4L * nextSize > 3L * table.buckets.length) {
                Table<K, V> grown = grow(table, key, hash, value, v);
                storage.table.write(v, grown);
            } else {
                bucket.write(v, new Node<>(key, hash, value, v, bucket.read(version)));
            }
            storage.size.write(v, nextSize);
        }
        return publish(v);
    }

    private Table<K, V> grow(Table<K, V> old, K key, int hash, V value, long nextVersion) {
        Node<K, V>[] heads = newHeads(Math.multiplyExact(old.buckets.length, 2));
        for (FatField<Node<K, V>> bucket : old.buckets) {
            for (Node<K, V> node = bucket.read(version); node != null; node = node.next.read(version)) {
                prepend(heads, node.key, node.hash, node.value.read(version), nextVersion);
            }
        }
        prepend(heads, key, hash, value, nextVersion);
        return new Table<>(heads, nextVersion);
    }

    private static <K, V> void prepend(Node<K, V>[] heads, K key, int hash, V value, long version) {
        int index = hash & (heads.length - 1);
        heads[index] = new Node<>(key, hash, value, version, heads[index]);
    }

    @Override
    public PersistentHashMap<K, V> minus(K key) {
        requireLatest();
        int hash = hash(key);
        FatField<Node<K, V>> bucket = storage.table.read(version).bucket(hash);
        FatField<Node<K, V>> link = findLink(bucket, key, hash);
        Node<K, V> found = link.read(version);
        requireLatest();
        if (found == null) {
            return this;
        }
        long v = version + 1;
        link.write(v, found.next.read(version));
        storage.size.write(v, size() - 1);
        return publish(v);
    }

    @Override
    public Set<Entry<K, V>> entrySet() {
        return Collections.unmodifiableSet(new AbstractSet<>() {
            @Override
            public int size() {
                return PersistentHashMap.this.size();
            }

            @Override
            public Iterator<Entry<K, V>> iterator() {
                return new EntryIterator();
            }
        });
    }

    private final class EntryIterator implements Iterator<Entry<K, V>> {
        private final Table<K, V> table = storage.table.read(version);
        private int bucketIndex;
        private Node<K, V> next = nextBucket();

        private Node<K, V> nextBucket() {
            while (bucketIndex < table.buckets.length) {
                Node<K, V> head = table.buckets[bucketIndex++].read(version);
                if (head != null) {
                    return head;
                }
            }
            return null;
        }

        @Override
        public boolean hasNext() {
            return next != null;
        }

        @Override
        public Entry<K, V> next() {
            if (next == null) {
                throw new NoSuchElementException();
            }
            Node<K, V> node = next;
            next = node.next.read(version);
            if (next == null) {
                next = nextBucket();
            }
            return new SimpleImmutableEntry<>(node.key, node.value.read(version));
        }
    }

    @Override
    public Set<K> keySet() {
        return Collections.unmodifiableSet(super.keySet());
    }

    @Override
    public Collection<V> values() {
        return Collections.unmodifiableCollection(super.values());
    }

    @Override
    public V put(K key, V value) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void putAll(Map<? extends K, ? extends V> map) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void clear() {
        throw new UnsupportedOperationException();
    }

    @Override
    public V remove(Object key) {
        throw new UnsupportedOperationException();
    }

    @Override
    public boolean remove(Object key, Object value) {
        throw new UnsupportedOperationException();
    }

    @Override
    public V putIfAbsent(K key, V value) {
        throw new UnsupportedOperationException();
    }

    @Override
    public V replace(K key, V value) {
        throw new UnsupportedOperationException();
    }

    @Override
    public boolean replace(K key, V oldValue, V newValue) {
        throw new UnsupportedOperationException();
    }

    @Override
    public void replaceAll(BiFunction<? super K, ? super V, ? extends V> function) {
        throw new UnsupportedOperationException();
    }

    @Override
    public V compute(K key, BiFunction<? super K, ? super V, ? extends V> function) {
        throw new UnsupportedOperationException();
    }

    @Override
    public V computeIfAbsent(K key, Function<? super K, ? extends V> function) {
        throw new UnsupportedOperationException();
    }

    @Override
    public V computeIfPresent(K key, BiFunction<? super K, ? super V, ? extends V> function) {
        throw new UnsupportedOperationException();
    }

    @Override
    public V merge(K key, V value, BiFunction<? super V, ? super V, ? extends V> function) {
        throw new UnsupportedOperationException();
    }
}
