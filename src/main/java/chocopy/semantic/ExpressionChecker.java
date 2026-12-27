package chocopy.semantic;

import chocopy.ast.Expr;
import chocopy.ast.Expr.BinaryExpr;
import chocopy.ast.Expr.BooleanLiteral;
import chocopy.ast.Expr.CallExpr;
import chocopy.ast.Expr.Identifier;
import chocopy.ast.Expr.IfExpr;
import chocopy.ast.Expr.IndexExpr;
import chocopy.ast.Expr.IntegerLiteral;
import chocopy.ast.Expr.ListExpr;
import chocopy.ast.Expr.MemberExpr;
import chocopy.ast.Expr.MethodCallExpr;
import chocopy.ast.Expr.NoneLiteral;
import chocopy.ast.Expr.StringLiteral;
import chocopy.ast.Expr.UnaryExpr;
import chocopy.ast.Node;
import chocopy.semantic.Symbol.ClassName;
import chocopy.semantic.Symbol.Function;
import chocopy.semantic.Symbol.Variable;
import chocopy.types.FuncType;
import chocopy.types.ValueType;
import chocopy.types.ValueType.ClassValueType;
import chocopy.types.ValueType.ListValueType;

import java.util.List;

/**
 * Infers the type of an expression by the typing rules of the language.
 *
 * <p>An ill-typed expression still gets the most specific type that makes
 * sense, so that one mistake does not cause a chain of further errors.
 */
final class ExpressionChecker {
    private final Annotations annotations;
    private final ClassTable classes;

    ExpressionChecker(Annotations annotations, ClassTable classes) {
        this.annotations = annotations;
        this.classes = classes;
    }

    /** Checks an expression, records its type and returns it. */
    ValueType check(Expr expression, Scope scope) {
        ValueType type = switch (expression) {
            case IntegerLiteral ignored -> ValueType.INT;
            case BooleanLiteral ignored -> ValueType.BOOL;
            case StringLiteral ignored -> ValueType.STR;
            case NoneLiteral ignored -> ValueType.NONE;
            case Identifier identifier -> variable(identifier, scope);
            case UnaryExpr unary -> unary(unary, scope);
            case BinaryExpr binary -> binary(binary, scope);
            case IfExpr conditional -> conditional(conditional, scope);
            case ListExpr list -> list(list, scope);
            case IndexExpr index -> index(index, scope);
            case MemberExpr member -> attribute(member, scope);
            case CallExpr call -> call(call, scope);
            case MethodCallExpr call -> methodCall(call, scope);
        };
        annotations.setType(expression, type);
        return type;
    }

    private ValueType variable(Identifier identifier, Scope scope) {
        if (scope.lookup(identifier.name()) instanceof Variable variable) {
            return variable.type();
        }
        annotations.report(identifier, "Not a variable: " + identifier.name());
        return ValueType.OBJECT;
    }

    private ValueType unary(UnaryExpr unary, Scope scope) {
        ValueType operand = check(unary.operand(), scope);
        ValueType expected = unary.operator().equals("not") ? ValueType.BOOL : ValueType.INT;
        if (!operand.equals(expected)) {
            annotations.report(unary, "Cannot apply operator `" + unary.operator()
                    + "` on type `" + operand + "`");
        }
        return expected;
    }

    private ValueType binary(BinaryExpr binary, Scope scope) {
        ValueType left = check(binary.left(), scope);
        ValueType right = check(binary.right(), scope);
        boolean bothInt = left.equals(ValueType.INT) && right.equals(ValueType.INT);

        return switch (binary.operator()) {
            case "+" -> plus(binary, left, right);
            case "-", "*", "//", "%" -> result(binary, left, right, bothInt, ValueType.INT);
            case "<", "<=", ">", ">=" -> result(binary, left, right, bothInt, ValueType.BOOL);
            case "==", "!=" -> result(binary, left, right,
                    left.equals(right) && left.isPrimitive(), ValueType.BOOL);
            case "and", "or" -> result(binary, left, right,
                    left.equals(ValueType.BOOL) && right.equals(ValueType.BOOL), ValueType.BOOL);
            case "is" -> result(binary, left, right,
                    !left.isPrimitive() && !right.isPrimitive(), ValueType.BOOL);
            default -> throw new IllegalStateException("unknown operator " + binary.operator());
        };
    }

    /** {@code +} adds integers and concatenates strings or lists. */
    private ValueType plus(BinaryExpr binary, ValueType left, ValueType right) {
        if (left.equals(right) && (left.equals(ValueType.INT) || left.equals(ValueType.STR))) {
            return left;
        }
        if (left instanceof ListValueType first && right instanceof ListValueType second) {
            return new ListValueType(classes.join(first.elementType(), second.elementType()));
        }
        boolean anyInt = left.equals(ValueType.INT) || right.equals(ValueType.INT);
        return result(binary, left, right, false, anyInt ? ValueType.INT : ValueType.OBJECT);
    }

    private ValueType result(BinaryExpr binary, ValueType left, ValueType right,
            boolean wellTyped, ValueType type) {
        if (!wellTyped) {
            annotations.report(binary, "Cannot apply operator `" + binary.operator()
                    + "` on types `" + left + "` and `" + right + "`");
        }
        return type;
    }

    private ValueType conditional(IfExpr conditional, Scope scope) {
        condition(conditional.condition(), conditional, scope);
        ValueType then = check(conditional.thenExpr(), scope);
        ValueType otherwise = check(conditional.elseExpr(), scope);
        return classes.join(then, otherwise);
    }

    /** Checks a condition; the error goes on the construct that tests it. */
    void condition(Expr condition, Node owner, Scope scope) {
        ValueType type = check(condition, scope);
        if (!type.equals(ValueType.BOOL)) {
            annotations.report(owner, "Condition expression cannot be of type `" + type + "`");
        }
    }

    private ValueType list(ListExpr list, Scope scope) {
        ValueType element = null;
        for (Expr expression : list.elements()) {
            ValueType type = check(expression, scope);
            element = element == null ? type : classes.join(element, type);
        }
        return element == null ? ValueType.EMPTY : new ListValueType(element);
    }

    private ValueType index(IndexExpr expression, Scope scope) {
        ValueType container = check(expression.list(), scope);
        ValueType index = check(expression.index(), scope);
        ValueType element;
        if (container.equals(ValueType.STR)) {
            element = ValueType.STR;
        } else if (container instanceof ListValueType list) {
            element = list.elementType();
        } else {
            annotations.report(expression, "Cannot index into type `" + container + "`");
            return ValueType.OBJECT;
        }
        if (!index.equals(ValueType.INT)) {
            annotations.report(expression, "Index is of non-integer type `" + index + "`");
        }
        return element;
    }

    private ValueType attribute(MemberExpr expression, Scope scope) {
        ValueType object = check(expression.object(), scope);
        String name = expression.member().name();
        if (object instanceof ClassValueType type) {
            ClassInfo info = classes.find(type.className());
            ValueType attribute = info == null ? null : info.attribute(name);
            if (attribute != null) {
                return attribute;
            }
            annotations.report(expression, "There is no attribute named `" + name
                    + "` in class `" + object + "`");
        } else {
            nonClassMember(expression, object);
        }
        return ValueType.OBJECT;
    }

    private void nonClassMember(Node node, ValueType type) {
        annotations.report(node, "Cannot access member of non-class type `" + type + "`");
    }

    /** A call of a function, or of a class to construct an object. */
    private ValueType call(CallExpr call, Scope scope) {
        List<ValueType> arguments = arguments(call.args(), scope);
        Identifier name = call.function();
        Symbol symbol = scope.lookup(name.name());
        if (symbol instanceof Function function) {
            annotations.setType(name, function.type());
            checkArguments(call, function.type().parameters(), arguments, 0);
            return function.type().returnType();
        }
        if (symbol instanceof ClassName constructed) {
            checkArguments(call, List.of(), arguments, 0);
            return new ClassValueType(constructed.info().name());
        }
        annotations.report(call, "Not a function or class: " + name.name());
        return ValueType.OBJECT;
    }

    private ValueType methodCall(MethodCallExpr call, Scope scope) {
        MemberExpr member = call.method();
        ValueType object = check(member.object(), scope);
        List<ValueType> arguments = arguments(call.args(), scope);
        String name = member.member().name();
        if (!(object instanceof ClassValueType type)) {
            nonClassMember(call, object);
            return ValueType.OBJECT;
        }
        ClassInfo info = classes.find(type.className());
        FuncType method = info == null ? null : info.method(name);
        if (method == null) {
            annotations.report(call, "There is no method named `" + name
                    + "` in class `" + object + "`");
            return ValueType.OBJECT;
        }
        annotations.setType(member, method);
        // The receiver is the first parameter and has been matched by the lookup.
        List<ValueType> parameters = method.parameters().subList(1, method.parameters().size());
        checkArguments(call, parameters, arguments, 1);
        return method.returnType();
    }

    private List<ValueType> arguments(List<Expr> arguments, Scope scope) {
        return arguments.stream().map(argument -> check(argument, scope)).toList();
    }

    /**
     * Matches arguments against parameters and reports the first mismatch.
     *
     * @param offset position of the first parameter in the full signature
     */
    private void checkArguments(Node call, List<ValueType> parameters,
            List<ValueType> arguments, int offset) {
        if (parameters.size() != arguments.size()) {
            annotations.report(call, "Expected " + parameters.size() + " arguments; got "
                    + arguments.size());
            return;
        }
        for (int i = 0; i < parameters.size(); i++) {
            if (!classes.isAssignable(arguments.get(i), parameters.get(i))) {
                annotations.report(call, "Expected type `" + parameters.get(i) + "`; got type `"
                        + arguments.get(i) + "` in parameter " + (i + offset));
                return;
            }
        }
    }
}
