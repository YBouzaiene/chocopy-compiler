package chocopy.codegen;

import chocopy.types.ValueType;

import java.util.List;

/**
 * The function whose body is being compiled, or the top level.
 *
 * @param depth           nesting level, 0 for the top level
 * @param parameterCounts parameters of the function at each level from 1 to
 *                        {@code depth}; the static link sits just above them
 * @param returnType      null at the top level
 * @param epilogue        label that {@code return} jumps to
 */
record Frame(Scope scope, int depth, List<Integer> parameterCounts, ValueType returnType,
        String epilogue) {

    static Frame topLevel(Scope globals) {
        return new Frame(globals, 0, List.of(), null, null);
    }

    /** Offset from the frame pointer of the static link of the function at {@code level}. */
    int staticLinkOffset(int level) {
        return 4 * parameterCounts.get(level - 1);
    }
}
