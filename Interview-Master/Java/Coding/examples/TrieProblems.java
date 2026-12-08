import java.util.Objects;

/**
 * Trie problems.
 * Compile: javac --release 17 TrieProblems.java  |  Run: java TrieProblems
 */
public class TrieProblems {

    /** P50 Trie with insert, search, startsWith. Each operation is O(L) time, where L is word length. */
    static final class Trie {
        private static final class Node {
            final Node[] next = new Node[26];
            boolean end;
        }

        private final Node root = new Node();

        void insert(String word) {
            Node cur = root;
            for (int i = 0; i < word.length(); i++) {
                int c = word.charAt(i) - 'a';
                if (cur.next[c] == null) cur.next[c] = new Node();
                cur = cur.next[c];
            }
            cur.end = true;
        }

        boolean search(String word) {
            Node n = find(word);
            return n != null && n.end;
        }

        boolean startsWith(String prefix) {
            return find(prefix) != null;
        }

        private Node find(String s) {
            Node cur = root;
            for (int i = 0; i < s.length() && cur != null; i++) {
                cur = cur.next[s.charAt(i) - 'a'];
            }
            return cur;
        }
    }

    /** P51 Word dictionary with '.' wildcard: DFS over children at wildcard positions. O(L) typical, O(26^L) worst. */
    static final class WordDictionary {
        private static final class Node {
            final Node[] next = new Node[26];
            boolean end;
        }

        private final Node root = new Node();

        void addWord(String word) {
            Node cur = root;
            for (int i = 0; i < word.length(); i++) {
                int c = word.charAt(i) - 'a';
                if (cur.next[c] == null) cur.next[c] = new Node();
                cur = cur.next[c];
            }
            cur.end = true;
        }

        boolean search(String word) {
            return dfs(root, word, 0);
        }

        private boolean dfs(Node node, String w, int i) {
            if (node == null) return false;
            if (i == w.length()) return node.end;
            char ch = w.charAt(i);
            if (ch == '.') {
                for (Node child : node.next) {
                    if (child != null && dfs(child, w, i + 1)) return true;
                }
                return false;
            }
            return dfs(node.next[ch - 'a'], w, i + 1);
        }
    }

    static void check(String name, Object actual, Object expected) {
        if (!Objects.equals(actual, expected)) {
            throw new AssertionError(name + " expected=" + expected + " actual=" + actual);
        }
        System.out.println("PASS " + name);
    }

    public static void main(String[] args) {
        Trie trie = new Trie();
        trie.insert("apple");
        check("P50 search apple", trie.search("apple"), true);
        check("P50 search app", trie.search("app"), false);
        check("P50 startsWith app", trie.startsWith("app"), true);
        trie.insert("app");
        check("P50 search app after insert", trie.search("app"), true);
        check("P50 startsWith xyz", trie.startsWith("xyz"), false);

        WordDictionary wd = new WordDictionary();
        wd.addWord("bad");
        wd.addWord("dad");
        wd.addWord("mad");
        check("P51 search pad", wd.search("pad"), false);
        check("P51 search bad", wd.search("bad"), true);
        check("P51 search .ad", wd.search(".ad"), true);
        check("P51 search b..", wd.search("b.."), true);
        check("P51 search b...", wd.search("b..."), false);
    }
}
