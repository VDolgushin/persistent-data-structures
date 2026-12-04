package ru.persistent.map;

import java.util.AbstractMap;
import java.util.AbstractSet;
import java.util.Iterator;
import java.util.NoSuchElementException;
import java.util.Objects;
import java.util.Set;

import ru.persistent.internal.FatField;

/**
 * A persistent hash table with separate chaining. Lookups examine one bucket and
 * visit as many nodes as needed to find the key. An iterator visits each bucket
 * and each entry once. Reading a field with m revisions takes O(log m) time.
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
        Table(int capacity, long version) {
            buckets = (FatField<Node<K, V>>[]) new FatField<?>[capacity];
            for (int i = 0; i < capacity; i++) {
                buckets[i] = new FatField<>(version, null);
            }
        }

        FatField<Node<K, V>> bucket(int hash) {
            return buckets[hash & (buckets.length - 1)];
        }
    }

    private static final class Storage<K, V> {
        final FatField<Table<K, V>> table = new FatField<>(0, new Table<>(8, 0));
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
            bucket.write(v, new Node<>(key, hash, value, v, bucket.read(version)));
            storage.size.write(v, size() + 1);
        }
        return publish(v);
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
        return new AbstractSet<>() {
            @Override
            public int size() {
                return PersistentHashMap.this.size();
            }

            @Override
            public Iterator<Entry<K, V>> iterator() {
                return new EntryIterator();
            }
        };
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
}
