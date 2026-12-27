package chocopy.semantic;

import chocopy.ast.Declaration;
import chocopy.ast.Declaration.ClassDef;
import chocopy.ast.Declaration.FuncDef;
import chocopy.ast.Declaration.VarDef;
import chocopy.ast.Expr;
import chocopy.ast.Expr.Identifier;
import chocopy.ast.Expr.IndexExpr;
import chocopy.ast.Node;
import chocopy.ast.Program;
import chocopy.ast.Stmt;
import chocopy.ast.Stmt.AssignStmt;
import chocopy.ast.Stmt.ExprStmt;
import chocopy.ast.Stmt.ForStmt;
import chocopy.ast.Stmt.IfStmt;
import chocopy.ast.Stmt.ReturnStmt;
import chocopy.ast.Stmt.WhileStmt;
import chocopy.semantic.Symbol.Variable;
import chocopy.types.ValueType;
import chocopy.types.ValueType.ListValueType;

import java.util.ArrayList;
import java.util.List;

/** Second pass: type checks initial values and statements. */
final class TypeChecker {

    /** The function being checked; {@code returnType} is null at the top level. */
    private record Context(Scope scope, ValueType returnType) {
    }

    private final Annotations annotations;
    private final Declarations declarations;
    private final ClassTable classes;
    private final ExpressionChecker expressions;

    TypeChecker(Annotations annotations, Declarations declarations) {
        this.annotations = annotations;
        this.declarations = declarations;
        this.classes = declarations.classes();
        this.expressions = new ExpressionChecker(annotations, classes);
    }

    void check(Program program) {
        Context top = new Context(declarations.globals(), null);
        declarations(program.declarations(), top);
        statements(program.statements(), top);
    }

    private void declarations(List<Declaration> list, Context context) {
        for (Declaration declaration : list) {
            switch (declaration) {
                case VarDef variable -> initialValue(variable, context);
                case ClassDef classDef -> declarations(classDef.declarations(), context);
                case FuncDef function -> function(function);
                case Declaration.GlobalDecl ignored -> { }
                case Declaration.NonLocalDecl ignored -> { }
            }
        }
    }

    private void initialValue(VarDef variable, Context context) {
        ValueType value = expressions.check(variable.value(), context.scope());
        requireAssignable(variable, value, Types.of(variable.var().type()));
    }

    private void function(FuncDef function) {
        Context context = new Context(
                declarations.functions().get(function), Types.of(function.returnType()));
        declarations(function.declarations(), context);
        statements(function.statements(), context);
    }

    private void statements(List<Stmt> statements, Context context) {
        for (Stmt statement : statements) {
            statement(statement, context);
        }
    }

    private void statement(Stmt statement, Context context) {
        Scope scope = context.scope();
        switch (statement) {
            case ExprStmt expression -> expressions.check(expression.expr(), scope);
            case AssignStmt assignment -> assignment(assignment, scope);
            case ReturnStmt returned -> returned(returned, context);
            case IfStmt branch -> {
                expressions.condition(branch.condition(), branch, scope);
                statements(branch.thenBody(), context);
                statements(branch.elseBody(), context);
            }
            case WhileStmt loop -> {
                expressions.condition(loop.condition(), loop, scope);
                statements(loop.body(), context);
            }
            case ForStmt loop -> {
                forHeader(loop, scope);
                statements(loop.body(), context);
            }
        }
    }

    private void assignment(AssignStmt assignment, Scope scope) {
        ValueType value = expressions.check(assignment.value(), scope);
        List<ValueType> targets = new ArrayList<>();
        for (Expr target : assignment.targets()) {
            ValueType type = target(target, scope);
            if (type != null) {
                targets.add(type);
            }
        }
        // Only the leftmost mismatch is reported: a statement keeps one message.
        for (ValueType target : targets) {
            requireAssignable(assignment, value, target);
        }
        if (assignment.targets().size() > 1
                && value.equals(new ListValueType(ValueType.NONE))) {
            annotations.report(assignment,
                    "Right-hand side of multiple assignment may not be [<None>]");
        }
    }

    /** Checks the left side of an assignment; returns null if it cannot hold a value. */
    private ValueType target(Expr target, Scope scope) {
        if (target instanceof Identifier name) {
            ValueType type = assignableName(name, name, scope);
            annotations.setType(name, type == null ? ValueType.OBJECT : type);
            return type;
        }
        ValueType type = expressions.check(target, scope);
        if (target instanceof IndexExpr index
                && ValueType.STR.equals(annotations.typeOf(index.list()))) {
            annotations.report(target, "`str` is not a list type");
        }
        return type;
    }

    /**
     * The type of a variable that is about to be assigned, or null if the name
     * is not a variable. Assigning an outer variable needs a global or nonlocal
     * declaration.
     *
     * @param owner the node that gets the error if the name is not a variable
     */
    private ValueType assignableName(Identifier name, Node owner, Scope scope) {
        if (!(scope.lookup(name.name()) instanceof Variable variable)) {
            annotations.report(owner, "Not a variable: " + name.name());
            return null;
        }
        if (scope.own(name.name()) == null) {
            annotations.report(name, "Cannot assign to variable that is not explicitly "
                    + "declared in this scope: " + name.name());
        }
        return variable.type();
    }

    private void returned(ReturnStmt statement, Context context) {
        ValueType expected = context.returnType();
        if (expected == null) {
            annotations.report(statement, "Return statement cannot appear at the top level");
        } else if (statement.value() != null) {
            ValueType value = expressions.check(statement.value(), context.scope());
            requireAssignable(statement, value, expected);
        } else if (!classes.isAssignable(ValueType.NONE, expected)) {
            annotations.report(statement, "Expected type `" + expected + "`; got `None`");
        }
    }

    private void forHeader(ForStmt loop, Scope scope) {
        ValueType iterable = expressions.check(loop.iterable(), scope);
        ValueType element = null;
        if (iterable.equals(ValueType.STR)) {
            element = ValueType.STR;
        } else if (iterable instanceof ListValueType list) {
            element = list.elementType();
        } else {
            annotations.report(loop, "Cannot iterate over value of type `" + iterable + "`");
        }

        ValueType variable = assignableName(loop.identifier(), loop, scope);
        annotations.setType(loop.identifier(), variable == null ? ValueType.OBJECT : variable);
        if (element != null && variable != null) {
            requireAssignable(loop, element, variable);
        }
    }

    private void requireAssignable(Node node, ValueType value, ValueType expected) {
        if (!classes.isAssignable(value, expected)) {
            annotations.report(node,
                    "Expected type `" + expected + "`; got type `" + value + "`");
        }
    }
}
