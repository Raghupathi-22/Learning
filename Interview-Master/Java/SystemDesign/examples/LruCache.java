import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * LRU cache: HashMap for O(1) lookup + doubly linked list for O(1) recency updates.
 * Compile: javac --release 17 LruCache.java
 */
public class LruCache<K, V> {

    private static final class Node<K, V> {
        final K key;
        V value;
        Node<K, V> prev, next;
        Node(K key, V value) { this.key = key; this.value = value; }
    }

    private final int capacity;
    private final Map<K, Node<K, V>> index = new HashMap<>();
    private final Node<K, V> head = new Node<>(null, null);  // sentinel: most recent side
    private final Node<K, V> tail = new Node<>(null, null);  // sentinel: least recent side

    public LruCache(int capacity) {
        if (capacity <= 0) throw new IllegalArgumentException("capacity must be > 0");
        this.capacity = capacity;
        head.next = tail;
        tail.prev = head;
    }

    public synchronized Optional<V> get(K key) {
        Node<K, V> n = index.get(key);
        if (n == null) return Optional.empty();
        moveToFront(n);
        return Optional.of(n.value);
    }

    public synchronized void put(K key, V value) {
        Node<K, V> existing = index.get(key);
        if (existing != null) {
            existing.value = value;
            moveToFront(existing);
            return;
        }
        if (index.size() == capacity) {
            Node<K, V> lru = tail.prev;   // evict least recently used
            unlink(lru);
            index.remove(lru.key);
        }
        Node<K, V> n = new Node<>(key, value);
        index.put(key, n);
        addFront(n);
    }

    public synchronized int size() { return index.size(); }

    private void moveToFront(Node<K, V> n) {
        unlink(n);
        addFront(n);
    }

    private void addFront(Node<K, V> n) {
        n.next = head.next;
        n.prev = head;
        head.next.prev = n;
        head.next = n;
    }

    private void unlink(Node<K, V> n) {
        n.prev.next = n.next;
        n.next.prev = n.prev;
    }

    public static void main(String[] args) {
        LruCache<String, Integer> cache = new LruCache<>(2);
        cache.put("a", 1);
        cache.put("b", 2);
        assert cache.get("a").orElseThrow() == 1;     // a is now most recent
        cache.put("c", 3);                            // evicts b
        assert cache.get("b").isEmpty() : "b should be evicted";
        assert cache.get("a").isPresent();
        assert cache.get("c").orElseThrow() == 3;
        cache.put("a", 10);                           // update in place
        assert cache.get("a").orElseThrow() == 10;
        assert cache.size() == 2;

        System.out.println("LRU assertions passed. size=" + cache.size()
                + ", a=" + cache.get("a").orElse(-1) + ", c=" + cache.get("c").orElse(-1));
    }
}
