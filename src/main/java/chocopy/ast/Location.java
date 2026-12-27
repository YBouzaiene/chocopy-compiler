package chocopy.ast;

/** Source range of a node: first and last character, both counted from 1. */
public record Location(int firstLine, int firstColumn, int lastLine, int lastColumn) {

    /** Used where there is no source text to point at. */
    public static final Location NONE = new Location(0, 0, 0, 0);

    /** The range from the start of {@code first} to the end of {@code last}. */
    public static Location spanning(Location first, Location last) {
        return new Location(first.firstLine, first.firstColumn, last.lastLine, last.lastColumn);
    }
}
