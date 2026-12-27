package chocopy.json;

import chocopy.ast.Node;
import chocopy.ast.Node.CompilerError;
import chocopy.semantic.Annotations;

import java.lang.reflect.RecordComponent;
import java.util.List;

/**
 * Writes a syntax tree as indented JSON.
 *
 * <p>Each node or type becomes an object holding its "kind" (the record's simple
 * name), for nodes its "location", and one property per record component. A
 * typed tree additionally carries "inferredType" and "errorMsg".
 */
public final class AstJson {
    private static final String INDENT = "  ";

    private final StringBuilder out = new StringBuilder();
    private final Annotations annotations;

    private AstJson(Annotations annotations) {
        this.annotations = annotations;
    }

    /** A tree as the parser produced it. */
    public static String write(Node root) {
        return write(root, null);
    }

    /** A tree with what analysis found. */
    public static String write(Node root, Annotations annotations) {
        AstJson writer = new AstJson(annotations);
        writer.value(root, 0);
        return writer.out.append('\n').toString();
    }

    private void value(Object value, int depth) {
        if (value instanceof Record record) {
            object(record, depth);
        } else if (value instanceof List<?> list) {
            list(list, depth);
        } else if (value instanceof String text) {
            string(text);
        } else {
            // Integers, booleans and null print as JSON already.
            out.append(value);
        }
    }

    private void object(Record record, int depth) {
        out.append('{');
        newLine(depth + 1);
        property("kind");
        string(record.getClass().getSimpleName());

        if (record instanceof Node node) {
            next("location", depth);
            out.append('[')
                    .append(node.location().firstLine()).append(", ")
                    .append(node.location().firstColumn()).append(", ")
                    .append(node.location().lastLine()).append(", ")
                    .append(node.location().lastColumn())
                    .append(']');
            annotations(node, depth);
        }

        for (RecordComponent component : record.getClass().getRecordComponents()) {
            String name = component.getName();
            Object content = read(record, component);
            // "location" is written above; "syntax" marks parse errors only.
            boolean skipped = name.equals("location")
                    || record instanceof CompilerError && Boolean.FALSE.equals(content);
            if (!skipped) {
                next(name, depth);
                value(content, depth + 1);
            }
        }
        newLine(depth);
        out.append('}');
    }

    private void annotations(Node node, int depth) {
        if (annotations == null) {
            return;
        }
        if (annotations.errorOf(node) != null) {
            next("errorMsg", depth);
            string(annotations.errorOf(node));
        }
        if (annotations.typeOf(node) != null) {
            next("inferredType", depth);
            value(annotations.typeOf(node), depth + 1);
        }
    }

    /** Separates from the previous property and starts the next one. */
    private void next(String name, int depth) {
        out.append(',');
        newLine(depth + 1);
        property(name);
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

    private static Object read(Record record, RecordComponent component) {
        try {
            return component.getAccessor().invoke(record);
        } catch (ReflectiveOperationException e) {
            throw new IllegalStateException("cannot read " + component.getName(), e);
        }
    }
}
