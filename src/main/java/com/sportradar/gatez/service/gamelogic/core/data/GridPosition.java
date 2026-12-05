package com.sportradar.gatez.service.gamelogic.core.data;

import java.io.Serializable;

/**
 * An immutable (reel, row) coordinate on the slot grid. Both indices are non-negative.
 *
 * <p>Formerly a mutable Lombok bean whose hand-rolled {@code hashCode} multiplied the component
 * hashes ({@code 31 * result * rowHash}), so any coordinate on reel 0 or row 0 hashed to 0 and
 * collided en masse in the {@link java.util.HashSet} of explode positions. As a record, equality
 * and hashing are compiler-generated and correct.
 */
public record GridPosition(int reelInd, int rowInd)
        implements Comparable<GridPosition>, Serializable {

    public GridPosition {
        if (reelInd < 0 || rowInd < 0) {
            throw new IllegalArgumentException("[ERR] Reel ind and row ind must be non-negative");
        }
    }

    public static GridPosition of(int reelInd, int rowInd) {
        return new GridPosition(reelInd, rowInd);
    }

    @Override
    public int compareTo(GridPosition o) {
        int byReel = Integer.compare(this.reelInd, o.reelInd);
        return byReel != 0 ? byReel : Integer.compare(this.rowInd, o.rowInd);
    }
}
