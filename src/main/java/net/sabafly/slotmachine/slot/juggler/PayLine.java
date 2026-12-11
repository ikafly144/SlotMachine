package net.sabafly.slotmachine.slot.juggler;

public enum PayLine {
    TOP(2, 2, 2),
    CENTER(1, 1, 1),
    BOTTOM(0, 0, 0),
    LEFT_DIAGONAL(0, 1, 2),
    RIGHT_DIAGONAL(2, 1, 0);

    private final int left;
    private final int center;
    private final int right;

    PayLine(int left, int center, int right) {
        this.left = left;
        this.center = center;
        this.right = right;
    }

    public int get(ReelPosition pos) {
        return switch (pos) {
            case LEFT -> left;
            case CENTER -> center;
            case RIGHT -> right;
        };
    }
}
