package chocopy.codegen;

/** Assembly text under construction, with the few idioms used all over. */
final class Assembly {
    private final StringBuilder text = new StringBuilder();
    private int labels;

    void line(String line) {
        text.append(line).append('\n');
    }

    /** One instruction or directive, formatted like {@link String#format}. */
    void emit(String format, Object... arguments) {
        text.append("    ").append(String.format(format, arguments)).append('\n');
    }

    void label(String label) {
        line(label + ":");
    }

    String newLabel() {
        return "label_" + labels++;
    }

    void push(String register) {
        emit("addi sp, sp, -4");
        emit("sw %s, 0(sp)", register);
    }

    void pop(String register) {
        emit("lw %s, 0(sp)", register);
        emit("addi sp, sp, 4");
    }

    // Conditional branches only reach 4 KiB, so they skip over an unconditional jump.

    void jumpIfZero(String register, String target) {
        String next = newLabel();
        emit("bnez %s, %s", register, next);
        emit("j %s", target);
        label(next);
    }

    void jumpIfNotZero(String register, String target) {
        String next = newLabel();
        emit("beqz %s, %s", register, next);
        emit("j %s", target);
        label(next);
    }

    @Override
    public String toString() {
        return text.toString();
    }
}
