import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.Objects;

/**
 * Binary tree problems: depth, BST validation, level order, LCA, diameter, serialization.
 * Compile: javac --release 17 TreeProblems.java  |  Run: java TreeProblems
 */
public class TreeProblems {

    static final class TreeNode {
        int val;
        TreeNode left, right;
        TreeNode(int val) { this.val = val; }
        TreeNode(int val, TreeNode left, TreeNode right) { this.val = val; this.left = left; this.right = right; }
    }

    /** P23 Maximum depth: post-order recursion. O(n) time, O(h) stack. */
    static int maxDepth(TreeNode root) {
        if (root == null) return 0;
        return 1 + Math.max(maxDepth(root.left), maxDepth(root.right));
    }

    /** P24 Validate BST: pass (min, max) bounds down. Use long to avoid int overflow. O(n) time. */
    static boolean isValidBST(TreeNode root) {
        return validate(root, Long.MIN_VALUE, Long.MAX_VALUE);
    }

    private static boolean validate(TreeNode n, long lo, long hi) {
        if (n == null) return true;
        if (n.val <= lo || n.val >= hi) return false;
        return validate(n.left, lo, n.val) && validate(n.right, n.val, hi);
    }

    /** P25 Level order traversal with a queue (BFS by levels). O(n) time. */
    static List<List<Integer>> levelOrder(TreeNode root) {
        List<List<Integer>> out = new ArrayList<>();
        if (root == null) return out;
        Deque<TreeNode> q = new ArrayDeque<>();
        q.add(root);
        while (!q.isEmpty()) {
            int size = q.size();
            List<Integer> level = new ArrayList<>();
            for (int i = 0; i < size; i++) {
                TreeNode n = q.poll();
                level.add(n.val);
                if (n.left != null) q.add(n.left);
                if (n.right != null) q.add(n.right);
            }
            out.add(level);
        }
        return out;
    }

    /** P26 Lowest common ancestor in a general binary tree: return the node if found on either side. O(n). */
    static TreeNode lowestCommonAncestor(TreeNode root, TreeNode p, TreeNode q) {
        if (root == null || root == p || root == q) return root;
        TreeNode left = lowestCommonAncestor(root.left, p, q);
        TreeNode right = lowestCommonAncestor(root.right, p, q);
        if (left != null && right != null) return root;
        return left != null ? left : right;
    }

    /** P27 Diameter (longest path in edges): height function that also updates a global best. O(n). */
    static int diameter(TreeNode root) {
        int[] best = {0};
        height(root, best);
        return best[0];
    }

    private static int height(TreeNode n, int[] best) {
        if (n == null) return 0;
        int l = height(n.left, best), r = height(n.right, best);
        best[0] = Math.max(best[0], l + r);
        return 1 + Math.max(l, r);
    }

    /** P28 Serialize / deserialize with pre-order and '#' for null. O(n) time and space. */
    static String serialize(TreeNode root) {
        StringBuilder sb = new StringBuilder();
        serializeInto(root, sb);
        return sb.toString();
    }

    private static void serializeInto(TreeNode n, StringBuilder sb) {
        if (n == null) { sb.append("#,"); return; }
        sb.append(n.val).append(',');
        serializeInto(n.left, sb);
        serializeInto(n.right, sb);
    }

    static TreeNode deserialize(String data) {
        String[] tokens = data.split(",");
        int[] pos = {0};
        return deserializeFrom(tokens, pos);
    }

    private static TreeNode deserializeFrom(String[] tokens, int[] pos) {
        String t = tokens[pos[0]++];
        if (t.equals("#")) return null;
        TreeNode n = new TreeNode(Integer.parseInt(t));
        n.left = deserializeFrom(tokens, pos);
        n.right = deserializeFrom(tokens, pos);
        return n;
    }

    static void check(String name, Object actual, Object expected) {
        if (!Objects.equals(actual, expected)) {
            throw new AssertionError(name + " expected=" + expected + " actual=" + actual);
        }
        System.out.println("PASS " + name);
    }

    public static void main(String[] args) {
        //        3
        //       / \
        //      9   20
        //         /  \
        //        15   7
        TreeNode n15 = new TreeNode(15), n7 = new TreeNode(7), n9 = new TreeNode(9);
        TreeNode n20 = new TreeNode(20, n15, n7);
        TreeNode root = new TreeNode(3, n9, n20);

        check("P23 maxDepth", maxDepth(root), 3);
        check("P24 isValidBST (tree is not BST)", isValidBST(root), false);
        check("P24 isValidBST (valid)", isValidBST(new TreeNode(2, new TreeNode(1), new TreeNode(3))), true);
        check("P25 levelOrder", levelOrder(root).toString(), "[[3], [9, 20], [15, 7]]");
        check("P26 LCA of 9 and 7", lowestCommonAncestor(root, n9, n7).val, 3);
        check("P26 LCA of 15 and 7", lowestCommonAncestor(root, n15, n7).val, 20);
        check("P27 diameter", diameter(root), 3);       // 15-20-9 or 15-20-3-9 path counts edges
        String s = serialize(root);
        check("P28 round trip", serialize(deserialize(s)), s);
    }
}
