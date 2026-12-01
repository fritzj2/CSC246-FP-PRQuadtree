/*
 * PRQuadtree.java
 *
 * A point-region (PR) quadtree for 2D points, with insert, search and delete.
 * The design follows OpenDSA section 19.2 (The PR Quadtree).
 *
 * THE WORLD (the total square)
 *   The tree covers one 100 x 100 square. The origin is the TOP-LEFT corner, x grows to the
 *   right and y grows DOWNWARD:
 *
 *       (0,0) ------------------> x  (100,0)
 *         |                            |
 *         |        100 x 100           |
 *         v                            |
 *         y                            |
 *       (0,100) ------------------- (100,100)
 *
 *   So (0,0) is top-left, (100,0) is top-right, (0,100) is bottom-left and (100,100) is
 *   bottom-right. A point is valid if 0 <= x <= 100 and 0 <= y <= 100.
 *
 * HOW SPACE IS SPLIT
 *   Every internal node splits its square into four equal squares at the midpoint. The
 *   quadrants are always listed in the order NW, NE, SW, SE. "North" means small y (the top),
 *   "south" means large y (the bottom). For the 100 x 100 root, the midpoint is (50, 50):
 *       NW = x [0, 50)   y [0, 50)        NE = x [50, 100)  y [0, 50)
 *       SW = x [0, 50)   y [50, 100)      SE = x [50, 100)  y [50, 100)
 *   Each child is 50 x 50. Their children are 25 x 25, then 12.5 x 12.5, and so on.
 *   The split lines never depend on the data. The data only decides WHETHER a node splits,
 *   not WHERE, which is why a PR quadtree is a trie.
 *
 * BOUNDARY RULE
 *   A point exactly on a midline goes to the higher-coordinate side: x == midX goes east and
 *   y == midY goes south. So (50, 50) in the root goes to SE.
 *
 * DESIGN CHOICES TAKEN FROM OPENDSA
 *   1. Composite pattern: the NODES do the work. Each node class has its own insert, delete
 *      and search methods, and the tree class just calls them on the root. An insert or delete
 *      returns the node that should take the old node's place in its parent.
 *   2. Flyweight pattern: there is exactly ONE empty leaf object (FlyweightNode.INSTANCE) and
 *      every empty spot in the tree points at it. It is created once and never removed.
 *   3. Extrinsic state: a node does not store its own square. Because the flyweight is shared
 *      by many places, it could not store a location anyway. Instead every method receives the
 *      square it is working on as parameters: the top-left corner (x, y) and the side length
 *      'width'. For a child, the corner is computed from the parent and the width is halved.
 *   4. Internal nodes store no data. Leaves store at most one point. A leaf splits when a
 *      second point arrives (the split criterion is "more than one point").
 *
 * INVARIANTS
 *   - A leaf holds at most one point.
 *   - An internal node always has exactly four children and holds at least 2 points in its
 *     subtree. If a delete drops it below 2, it collapses into a leaf.
 *
 * CLASSES (all in this file)
 *   Point          an immutable (x, y) pair
 *   PRNode         the node interface: insert, delete, search (the composite)
 *   FlyweightNode  the single shared empty leaf
 *   LeafNode       a leaf that holds exactly one point
 *   InternalNode   four children in the order NW, NE, SW, SE
 *   PRQuadtree     the tree wrapper (public, has main)
 *
 * RUN
 *   javac PRQuadtree.java
 *   java PRQuadtree
 *
 * To split into one file per class, copy each class into its own file and make it public.
 */

/** An immutable 2D point. */
class Point {
    final double x;
    final double y;

    Point(double x, double y) {
        this.x = x;
        this.y = y;
    }

    // Two points are equal when both coordinates match. The nodes rely on this to detect
    // duplicates and to confirm that a leaf holds exactly the point being searched for.
    @Override
    public boolean equals(Object o) {
        if (this == o) return true;
        if (!(o instanceof Point)) return false;
        Point other = (Point) o;
        return Double.compare(x, other.x) == 0 && Double.compare(y, other.y) == 0;
    }

    @Override
    public int hashCode() {
        return 31 * Double.hashCode(x) + Double.hashCode(y);
    }

    @Override
    public String toString() {
        return "(" + x + ", " + y + ")";
    }
}

/**
 * The node interface (the "component" of the composite pattern).
 *
 * Every method that walks the tree receives the square of the node it is called on:
 *   x, y  = top-left corner of that square (y grows downward)
 *   width = side length of that square (the square is width x width)
 * For the root of the demo, that is x = 0, y = 0, width = 100.
 * This is extrinsic state: it is passed in, never stored inside a node.
 */
interface PRNode {

    // Inserts p into the subtree rooted at this node. Returns the node that must replace this
    // node in its parent. That may be this same node, or a new node when a flyweight becomes a
    // leaf or when a leaf becomes an internal node.
    PRNode insert(Point p, double x, double y, double width);

    // Removes p from the subtree rooted at this node. Returns the node that must replace this
    // node in its parent (possibly the flyweight, or a collapsed leaf).
    PRNode delete(Point p, double x, double y, double width);

    // Returns true if exactly p is stored in the subtree rooted at this node.
    boolean search(Point p, double x, double y, double width);

    // Number of edges on the longest path from this node down to a leaf (a leaf has height 0).
    int height();

    // Appends an indented text picture of this subtree to sb. 'label' is the quadrant name.
    void describe(StringBuilder sb, int depth, String label, double x, double y, double width);

    // Text for a square, for example "x [0.0, 50.0) y [50.0, 100.0)".
    static String region(double x, double y, double width) {
        return "x [" + x + ", " + (x + width) + ") y [" + y + ", " + (y + width) + ")";
    }

    static void indent(StringBuilder sb, int depth) {
        for (int i = 0; i < depth; i++) sb.append("    ");
    }
}

/**
 * The flyweight: the one empty leaf node, shared by every empty spot in the tree.
 *
 * Since this single object appears in many places, it can only hold information that is true
 * for ALL empty leaves. A location is not, which is why the location is passed in as a
 * parameter everywhere (extrinsic state) instead of being stored in the node.
 */
class FlyweightNode implements PRNode {
    // The one and only instance. Nodes compare against it with == to recognise "empty".
    static final FlyweightNode INSTANCE = new FlyweightNode();

    // Private constructor so nobody can create a second empty leaf.
    private FlyweightNode() {
    }

    // Inserting into an empty spot: replace the flyweight with a new leaf that holds p.
    @Override
    public PRNode insert(Point p, double x, double y, double width) {
        return new LeafNode(p);
    }

    // Nothing is stored here, so there is nothing to delete. Stay empty.
    @Override
    public PRNode delete(Point p, double x, double y, double width) {
        return this;
    }

    // An empty leaf never contains the point.
    @Override
    public boolean search(Point p, double x, double y, double width) {
        return false;
    }

    @Override
    public int height() {
        return 0;
    }

    // Empty leaves are skipped in the printout to keep it short, except when the whole tree is
    // empty (depth 0), where we show the root so the output is not blank.
    @Override
    public void describe(StringBuilder sb, int depth, String label, double x, double y, double width) {
        if (depth > 0) return;
        sb.append(label).append(" ").append(PRNode.region(x, y, width)).append(": empty\n");
    }
}

/** A leaf node holding exactly one point. */
class LeafNode implements PRNode {
    final Point point;

    LeafNode(Point point) {
        this.point = point;
    }

    // This leaf already holds a point, so adding a second one means the square must split:
    //   1. create a new internal node (it starts with four flyweight children)
    //   2. insert the old point into it, then insert the new point into it
    //   3. return the internal node so the parent stores it in place of this leaf
    // If the two points fall in the same quadrant again, the second insert reaches a leaf and
    // splits again. That repeats one level at a time until the two points land in different
    // quadrants. If p equals the stored point, nothing changes (it is a duplicate).
    @Override
    public PRNode insert(Point p, double x, double y, double width) {
        if (point.equals(p)) return this;
        PRNode node = new InternalNode();
        node = node.insert(point, x, y, width);
        node = node.insert(p, x, y, width);
        return node;
    }

    // If this leaf holds p, replace it with the flyweight (the spot becomes empty).
    @Override
    public PRNode delete(Point p, double x, double y, double width) {
        if (point.equals(p)) return FlyweightNode.INSTANCE;
        return this;
    }

    // Found only if the stored point is exactly p.
    @Override
    public boolean search(Point p, double x, double y, double width) {
        return point.equals(p);
    }

    @Override
    public int height() {
        return 0;
    }

    @Override
    public void describe(StringBuilder sb, int depth, String label, double x, double y, double width) {
        PRNode.indent(sb, depth);
        sb.append(label).append(" ").append(PRNode.region(x, y, width))
          .append(": point ").append(point).append("\n");
    }
}

/**
 * An internal node: four children in the order NW, NE, SW, SE. It stores no data, it only
 * records that its square was split into four equal quadrants.
 */
class InternalNode implements PRNode {
    // Child indexes. Bit 0 means "east" and bit 1 means "south", which keeps the math short:
    //   NW = 0 (00), NE = 1 (01), SW = 2 (10), SE = 3 (11)
    static final int NW = 0;
    static final int NE = 1;
    static final int SW = 2;
    static final int SE = 3;
    static final String[] NAMES = {"NW", "NE", "SW", "SE"};

    private final PRNode[] children = new PRNode[4];

    // A new internal node starts with every child pointing at the shared flyweight.
    InternalNode() {
        for (int q = 0; q < 4; q++) {
            children[q] = FlyweightNode.INSTANCE;
        }
    }

    // Which quadrant of the square (x, y, width) contains p?
    // We compute the midpoint and compare. A point on a midline goes to the higher side:
    // east when p.x >= midX, south when p.y >= midY (y grows downward, so larger y is lower).

    // could be erased
    private static int quadrantOf(Point p, double x, double y, double width) {
        double midX = x + width / 2;
        double midY = y + width / 2;
        int east = (p.x >= midX) ? 1 : 0;   // bit 0
        int south = (p.y >= midY) ? 2 : 0;  // bit 1
        return south + east;
    }

    // Top-left x of quadrant q: shift right by half a side if q is on the east side.
    private static double childX(int q, double x, double width) {
        return x + (((q & 1) != 0) ? width / 2 : 0);
    }

    // Top-left y of quadrant q: shift down by half a side if q is on the south side.
    // Example: for the 100 x 100 root, SE starts at (50, 50) and NE starts at (50, 0).
    private static double childY(int q, double y, double width) {
        return y + (((q & 2) != 0) ? width / 2 : 0);
    }

    // Pass the point to the child whose square contains it. The child is half as wide and its
    // corner is computed from ours. Whatever node the child returns is stored back in its slot
    // (the child may have changed from a flyweight to a leaf, or from a leaf to an internal node).
    @Override
    public PRNode insert(Point p, double x, double y, double width) {
        int q = quadrantOf(p, x, y, width);
        children[q] = children[q].insert(p, childX(q, x, width), childY(q, y, width), width / 2);
        return this;
    }

    // Same routing as insert. After the child has done its delete, this node checks whether it
    // still needs to exist. Because this runs at every level on the way back up, one delete
    // can collapse several levels in a row (it undoes a chain of splits).
    @Override
    public PRNode delete(Point p, double x, double y, double width) {
        int q = quadrantOf(p, x, y, width);
        children[q] = children[q].delete(p, childX(q, x, width), childY(q, y, width), width / 2);
        return collapseIfPossible();
    }

    // An internal node must hold at least 2 points. Check the four children:
    //   - any internal child holds at least 2 points, so keep this node
    //   - if all four are leaves, count the real (non-flyweight) leaves:
    //        2 or more -> keep this node
    //        exactly 1 -> replace this node with that single leaf
    //        0         -> replace with the flyweight (defensive, delete cannot normally reach it)
    private PRNode collapseIfPossible() {
        LeafNode onlyLeaf = null;
        int count = 0;
        for (PRNode child : children) {
            if (child instanceof InternalNode) {
                return this;
            }
            if (child != FlyweightNode.INSTANCE) {  // pointer comparison recognises the flyweight
                count++;
                onlyLeaf = (LeafNode) child;
            }
        }
        if (count >= 2) return this;
        return (count == 1) ? onlyLeaf : FlyweightNode.INSTANCE;
    }

    // Follow the single child whose square contains p. Only one child is visited per level,
    // so the cost is the depth of the tree.
    @Override
    public boolean search(Point p, double x, double y, double width) {
        int q = quadrantOf(p, x, y, width);
        return children[q].search(p, childX(q, x, width), childY(q, y, width), width / 2);
    }

    @Override
    public int height() {
        int tallest = 0;
        for (PRNode child : children) {
            tallest = Math.max(tallest, child.height());
        }
        return 1 + tallest;
    }

    @Override
    public void describe(StringBuilder sb, int depth, String label, double x, double y, double width) {
        PRNode.indent(sb, depth);
        sb.append(label).append(" ").append(PRNode.region(x, y, width)).append(": internal\n");
        for (int q = 0; q < 4; q++) {
            children[q].describe(sb, depth + 1, NAMES[q], childX(q, x, width), childY(q, y, width), width / 2);
        }
    }
}

/** The PR quadtree itself: a thin wrapper that owns the root and passes the world square down. */
public class PRQuadtree {
    private final double worldSize;  // side length of the total square (100 in the demo)
    private PRNode root;             // starts as the flyweight (an empty tree)
    private int size;                // number of points stored

    /**
     * Creates an empty tree covering a worldSize x worldSize square whose top-left corner is
     * (0, 0), with x growing right and y growing down. For example, new PRQuadtree(100) covers
     * (0, 0) top-left to (100, 100) bottom-right.
     */
    public PRQuadtree(double worldSize) {
        if (worldSize <= 0) {
            throw new IllegalArgumentException("worldSize must be positive");
        }
        this.worldSize = worldSize;
        this.root = FlyweightNode.INSTANCE;
        this.size = 0;
    }

    public int size() {
        return size;
    }

    // Is the point inside the world? All four edges count as inside.
    private boolean inWorld(Point p) {
        return p.x >= 0 && p.x <= worldSize && p.y >= 0 && p.y <= worldSize;
    }

    /**
     * Inserts a point. Returns true if it was added, false if it was rejected because it is
     * outside the world or already in the tree.
     *
     * How: reject bad input, then tell the root to insert starting from the world square
     * (corner (0, 0), width worldSize). The root returns whatever node should be the new root.
     */
    public boolean insert(Point p) {
        if (!inWorld(p)) return false;  // outside the world square
        if (search(p)) return false;    // duplicate (identical points would split forever)
        root = root.insert(p, 0, 0, worldSize);
        size++;
        return true;
    }

    /**
     * Returns true if exactly this point is stored in the tree.
     *
     * How: ask the root to search from the world square. Each internal node forwards the call
     * to the one child containing the point, until a leaf (or the flyweight) answers.
     */
    public boolean search(Point p) {
        return inWorld(p) && root.search(p, 0, 0, worldSize);
    }

    /**
     * Deletes a point. Returns true if it was found and removed, false if it was not in the tree.
     *
     * How: ask the root to delete from the world square. The leaf holding the point turns into
     * the flyweight, and each node on the way back up may collapse into a leaf.
     */
    public boolean delete(Point p) {
        if (!search(p)) return false;
        root = root.delete(p, 0, 0, worldSize);
        size--;
        return true;
    }

    /** Number of edges on the longest root-to-leaf path. A tree that is one leaf has height 0. */
    public int height() {
        return root.height();
    }

    /**
     * Returns an indented text picture of the tree. Each line shows a node's quadrant label and
     * its square. Empty leaves are skipped to keep the output short, so a missing quadrant
     * under an internal node just means it is empty.
     */
    public String toTreeString() {
        StringBuilder sb = new StringBuilder();
        root.describe(sb, 0, "root", 0, 0, worldSize);
        return sb.toString();
    }

    // ------------------------------------------------------------------------------------
    // DEMO
    // ------------------------------------------------------------------------------------

    public static void main(String[] args) {
        // The world is a 100 x 100 square. Origin (0, 0) is the top-left corner, x grows right,
        // y grows down. The root's midpoint is (50, 50) and its quadrants are 50 x 50 squares.
        PRQuadtree tree = new PRQuadtree(100);

        Point a = new Point(20, 20);  // NW of the root (top-left)
        Point b = new Point(80, 20);  // NE of the root (top-right)
        Point c = new Point(20, 80);  // SW of the root (bottom-left)
        Point d = new Point(80, 80);  // SE of the root (bottom-right)
        Point e = new Point(30, 90);  // SW of the root too: shares a quadrant with c, so SW splits
        Point f = new Point(21, 79);  // extremely close to c: forces a long chain of splits
        Point g = new Point(60, 10);  // NE of the root too: shares a quadrant with b
        Point h = new Point(55, 45);  // NE of the root too: a third point in that quadrant
        Point i = new Point(50, 50);  // exactly on both midlines of the root, so it goes to SE
        Point[] all = {a, b, c, d, e, f, g, h, i};

        System.out.println("=== 1. Insert into a 100 x 100 world (origin top-left, y down) ===");
        for (Point p : all) {
            System.out.println("insert " + p + " -> " + tree.insert(p));
        }
        System.out.println("size = " + tree.size() + ", height = " + tree.height());
        System.out.println(tree.toTreeString());

        System.out.println("=== 2. Search ===");
        System.out.println("search " + c + " -> " + tree.search(c));                       // true
        System.out.println("search " + f + " -> " + tree.search(f));                       // true
        System.out.println("search (21.0, 80.0) -> " + tree.search(new Point(21, 80)));    // false: near miss
        System.out.println("search (95.0, 5.0) -> " + tree.search(new Point(95, 5)));      // false: empty area
        System.out.println("search (150.0, 20.0) -> " + tree.search(new Point(150, 20)));  // false: outside world

        System.out.println();
        System.out.println("=== 3. Rejected inserts ===");
        System.out.println("insert duplicate (20.0, 80.0) -> " + tree.insert(new Point(20, 80)));  // false
        System.out.println("insert (150.0, 20.0) -> " + tree.insert(new Point(150, 20)));          // false
        System.out.println("size is still " + tree.size());

        System.out.println();
        System.out.println("=== 4. Delete f = (21, 79): the chain of splits below collapses ===");
        System.out.println("delete " + f + " -> " + tree.delete(f));
        System.out.println("size = " + tree.size() + ", height = " + tree.height());
        System.out.println(tree.toTreeString());
        System.out.println("delete (1.0, 1.0) -> " + tree.delete(new Point(1, 1)));  // false: not in tree

        System.out.println();
        System.out.println("=== 5. Shape does not depend on insertion order ===");
        PRQuadtree reversed = new PRQuadtree(100);
        for (int k = all.length - 1; k >= 0; k--) {
            if (all[k] != f) reversed.insert(all[k]);  // same points as 'tree' now holds, opposite order
        }
        System.out.println("same tree shape: " + tree.toTreeString().equals(reversed.toTreeString()));

        System.out.println();
        System.out.println("=== 6. Delete everything ===");
        for (Point p : all) {
            tree.delete(p);  // f was already deleted, so that call just returns false
        }
        System.out.println("size = " + tree.size() + ", height = " + tree.height());
        System.out.println(tree.toTreeString());
    }
}

