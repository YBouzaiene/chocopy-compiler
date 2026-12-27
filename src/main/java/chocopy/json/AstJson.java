package chocopy.json;

import chocopy.ast.Node;

import java.lang.reflect.RecordComponent;
import java.util.List;

/**
 * Writes a syntax tree as indented JSON.
 *
 * <p>Each node becomes an object holding its "kind" (the record's simple name),
 * its "location" and one property per remaining record component.
 */
public final class AstJson {
    private static final String INDENT = "  ";

    private final StringBuilder out = new StringBuilder();

    private AstJson() {
    }

    public static String write(Node root) {
        AstJson writer = new AstJson();
        writer.node(root, 0);
        return writer.out.append('\n').toString();
    }

    private void value(Object value, int depth) {
        if (value instanceof Node node) {
            node(node, depth);
        } else if (value instanceof List<?> list) {
            list(list, depth);
        } else if (value instanceof String text) {
            string(text);
        } else {
            // Integers, booleans and null print as JSON already.
            out.append(value);
        }
    }

    private void node(Node node, int depth) {
        out.append('{');
        newLine(depth + 1);
        property("kind");
        string(node.getClass().getSimpleName());
        out.append(',');
        newLine(depth + 1);
        property("location");
        out.append('[')
                .append(node.location().firstLine()).append(", ")
                .append(node.location().firstColumn()).append(", ")
                .append(node.location().lastLine()).append(", ")
                .append(node.location().lastColumn())
                .append(']');

        for (RecordComponent component : node.getClass().getRecordComponents()) {
            if (component.getName().equals("location")) {
                continue;
            }
            out.append(',');
            newLine(depth + 1);
            property(component.getName());
            value(read(node, component), depth + 1);
        }
        newLine(depth);
        out.append('}');
    }

    private void list(List<?> list, int depth) {
        if (list.isEmpty()) {
            out.append("[]");
            return;
        }
        out.append('[');
        for (int i = 0; i < list.size(); i++) {
            if (i > 0) {
                out.append(',');
            }
            newLine(depth + 1);
            value(list.get(i), depth + 1);
        }
        newLine(depth);
        out.append(']');
    }

    private void property(String name) {
        string(name);
        out.append(": ");
    }

    private void string(String text) {
        out.append('"');
        for (char c : text.toCharArray()) {
            switch (c) {
                case '"' -> out.append("\\\"");
                case '\\' -> out.append("\\\\");
                case '\n' -> out.append("\\n");
                case '\t' -> out.append("\\t");
                default -> {
                    if (c < 0x20) {
                        out.append(String.format("\\u%04x", (int) c));
                    } else {
                        out.append(c);
                    }
                }
            }
        }
        out.append('"');
    }

    private void newLine(int depth) {
        out.append('\n').append(INDENT.repeat(depth));
    }

    private static Object read(Node node, RecordComponent component) {
        try {
            return component.getAccessor().invoke(node);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("cannot read " + component.getName(), e);
        }
    }
}
