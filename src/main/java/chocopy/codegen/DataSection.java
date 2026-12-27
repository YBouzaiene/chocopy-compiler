package chocopy.codegen;

import chocopy.ast.Expr.BooleanLiteral;
import chocopy.ast.Expr.IntegerLiteral;
import chocopy.ast.Expr.Literal;
import chocopy.ast.Expr.NoneLiteral;
import chocopy.ast.Expr.StringLiteral;
import chocopy.types.ValueType;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

/**
 * Everything that exists before the program starts: prototypes, dispatch tables,
 * global variables and constant objects.
 */
final class DataSection {
    static final int INT_TAG = 1;
    static final int BOOL_TAG = 2;
    static final int STR_TAG = 3;
    static final int LIST_TAG = -1;
    static final int OBJECT_TAG = 4;

    private final Assembly data = new Assembly();
    private final Map<String, String> strings = new HashMap<>();
    private final Map<Integer, String> integers = new HashMap<>();

    DataSection() {
        data.line(".data");
    }

    /** A global variable or a table: a label followed by words. */
    void words(String label, List<String> words) {
        data.line(".globl " + label);
        data.label(label);
        for (String word : words) {
            data.emit(".word %s", word);
        }
    }

    /**
     * The word that represents a literal stored in a variable of the given type:
     * a plain number for {@code int} and {@code bool}, otherwise an address.
     */
    String word(Literal literal, ValueType type) {
        boolean unboxed = type.equals(ValueType.INT) || type.equals(ValueType.BOOL);
        return switch (literal) {
            case NoneLiteral ignored -> "0";
            case IntegerLiteral number -> unboxed
                    ? Integer.toString(number.value()) : integer(number.value());
            case BooleanLiteral bool -> unboxed
                    ? bool.value() ? "1" : "0" : bool.value() ? "true_object" : "false_object";
            case StringLiteral string -> string(string.value());
        };
    }

    /** The label of a constant {@code int} object. */
    private String integer(int value) {
        return integers.computeIfAbsent(value, v -> {
            String label = "const_int_" + integers.size();
            words(label, List.of("" + INT_TAG, "4", "$int$dispatchTable", "" + v));
            return label;
        });
    }

    /** The label of a constant {@code str} object. */
    String string(String value) {
        String known = strings.get(value);
        if (known != null) {
            return known;
        }
        String label = "const_str_" + strings.size();
        strings.put(value, label);
        // Four words of header and length, then the characters and a zero byte.
        words(label, List.of("" + STR_TAG, "" + (4 + value.length() / 4 + 1),
                "$str$dispatchTable", "" + value.length()));
        // The assembler does not understand every escape in .string, so spell out bytes.
        data.emit(".byte %s", bytes(value));
        data.emit(".align 2");
        return label;
    }

    /** The characters of a string and the terminating zero. */
    private static String bytes(String value) {
        return value.chars().mapToObj(c -> c + ", ").collect(Collectors.joining()) + "0";
    }

    @Override
    public String toString() {
        return data.toString();
    }
}
