//note this is a complete file containing all our methods and structure for the problem
public class PRQuadtree {

    static class Point {
        double x, y;

        Point(double x, double y) {
            this.x = x;
            this.y = y;
        }

        boolean equalsPoint(Point other) {
            return other != null && Double.compare(this.x, other.x) == 0
                    && Double.compare(this.y, other.y) == 0;
        }

        @Override
        public String toString() {
            return "(" + x + ", " + y + ")";
        }
    }

    static class QuadNode {
        Point pos;
        int data;

        QuadNode(Point pos, int data) {
            this.pos = pos;
            this.data = data;
        }

        @Override
        public String toString() {
            return pos + " -> " + data;
        }
    }

    private final Point topLeft;
    private final Point botRight;
    private QuadNode storedNode;
    private boolean divided;

    private PRQuadtree topLeftTree;
    private PRQuadtree topRightTree;
    private PRQuadtree botLeftTree;
    private PRQuadtree botRightTree;

    //creating the tree
    public PRQuadtree(Point topLeft, Point botRight) {
        if (topLeft.x >= botRight.x || topLeft.y >= botRight.y) {
            throw new IllegalArgumentException("Invalid bounding box coordinates.");
        }
        this.topLeft = topLeft;
        this.botRight = botRight;
        this.storedNode = null;
        this.divided = false;
    }

    private boolean inBoundary(Point p) {
        return p != null
                && p.x >= topLeft.x && p.x <= botRight.x
                && p.y >= topLeft.y && p.y <= botRight.y;
    }

    private void subdivide() {
        double midX = (topLeft.x + botRight.x) / 2.0;
        double midY = (topLeft.y + botRight.y) / 2.0;

        topLeftTree = new PRQuadtree(
                new Point(topLeft.x, topLeft.y),
                new Point(midX, midY)
        );
        topRightTree = new PRQuadtree(
                new Point(midX, topLeft.y),
                new Point(botRight.x, midY)
        );
        botLeftTree = new PRQuadtree(
                new Point(topLeft.x, midY),
                new Point(midX, botRight.y)
        );
        botRightTree = new PRQuadtree(
                new Point(midX, midY),
                new Point(botRight.x, botRight.y)
        );
        divided = true;
    }

    private boolean insertIntoChild(QuadNode node) {
        double midX = (topLeft.x + botRight.x) / 2.0;
        double midY = (topLeft.y + botRight.y) / 2.0;

        if (node.pos.x <= midX) {
            if (node.pos.y <= midY) {
                return topLeftTree.insert(node);
            } else {
                return botLeftTree.insert(node);
            }
        } else {
            if (node.pos.y <= midY) {
                return topRightTree.insert(node);
            } else {
                return botRightTree.insert(node);
            }
        }
    }

    //insert
    public boolean insert(QuadNode node) {
        if (node == null || !inBoundary(node.pos)) {
            return false;
        }

        //if already subdivided, route to the matching quadrant
        if (divided) {
            return insertIntoChild(node);
        }

        //empty region, store, directly
        if (storedNode == null) {
            storedNode = node;
            return true;
        }

        //update value if exact same point is re-inserted
        if (storedNode.pos.equalsPoint(node.pos)) {
            storedNode.data = node.data;
            return true;
        }

        if (Math.abs(botRight.x - topLeft.x) < 1e-9 && Math.abs(botRight.y - topLeft.y) < 1e-9) {
            return false;
        }

        //region already holds one point: 
        QuadNode existing = storedNode;
        storedNode = null;
        subdivide();
        //subdivide and re-insert both
        insertIntoChild(existing);
        return insertIntoChild(node);
    }

    //search
    public QuadNode search(Point p) {
        if (!inBoundary(p)) {
            return null;
        }

        if (!divided) {
            if (storedNode != null && storedNode.pos.equalsPoint(p)) {
                return storedNode;
            }
            return null;
        }

        double midX = (topLeft.x + botRight.x) / 2.0;
        double midY = (topLeft.y + botRight.y) / 2.0;

        if (p.x <= midX) {
            return (p.y <= midY) ? topLeftTree.search(p) : botLeftTree.search(p);
        } else {
            return (p.y <= midY) ? topRightTree.search(p) : botRightTree.search(p);
        }
    }

    //delete method solution
    public boolean delete(Point p) {
        if (!inBoundary(p)) {
            return false;
        }

        if (!divided) {
            if (storedNode != null && storedNode.pos.equalsPoint(p)) {
                storedNode = null;
                return true;
            }
            return false;
        }

        double midX = (topLeft.x + botRight.x) / 2.0;
        double midY = (topLeft.y + botRight.y) / 2.0;

        boolean removed;
        if (p.x <= midX) {
            removed = (p.y <= midY) ? topLeftTree.delete(p) : botLeftTree.delete(p);
        } else {
            removed = (p.y <= midY) ? topRightTree.delete(p) : botRightTree.delete(p);
        }

        if (removed) {
            tryMergeChildren();
        }
        return removed;
    }

    //helper method to collapse the nodes into a previous internal node new pointer
    private void tryMergeChildren() {
        if (!divided) {
            return;
        }
        if (topLeftTree.divided || topRightTree.divided
                || botLeftTree.divided || botRightTree.divided) {
            return;
        }

        int nonEmptyCount = 0;
        QuadNode singleLeaf = null;

        PRQuadtree[] children = {topLeftTree, topRightTree, botLeftTree, botRightTree};
        for (PRQuadtree child : children) {
            if (child.storedNode != null) {
                nonEmptyCount++;
                singleLeaf = child.storedNode;
            }
        }

        if (nonEmptyCount <= 1) {
            storedNode = singleLeaf;
            divided = false;
            topLeftTree = null;
            topRightTree = null;
            botLeftTree = null;
            botRightTree = null;
        }
    }

    public static void main(String[] args) {
        //examples -- testing the methods
        //create PR-Quadtree
        PRQuadtree tree = new PRQuadtree(new Point(0, 0), new Point(8, 8));

        //insert points
        tree.insert(new QuadNode(new Point(1, 1), 10));
        tree.insert(new QuadNode(new Point(2, 5), 20));
        tree.insert(new QuadNode(new Point(7, 6), 30));

        //search points
        System.out.println("Search (2, 5): " + tree.search(new Point(2, 5)));
        System.out.println("Search (4, 4): " + tree.search(new Point(4, 4)));

        //delete point and verify
        System.out.println("Delete (2, 5): " + tree.delete(new Point(2, 5)));
        System.out.println("Search (2, 5) after delete: " + tree.search(new Point(2, 5)));
    }
}