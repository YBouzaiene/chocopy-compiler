package chocopy.semantic;

import chocopy.ast.Declaration;
import chocopy.ast.Declaration.ClassDef;
import chocopy.ast.Declaration.FuncDef;
import chocopy.ast.Declaration.GlobalDecl;
import chocopy.ast.Declaration.NonLocalDecl;
import chocopy.ast.Declaration.VarDef;
import chocopy.ast.Expr.Identifier;
import chocopy.ast.Node.TypedVar;
import chocopy.ast.Program;
import chocopy.ast.Stmt;
import chocopy.ast.Stmt.IfStmt;
import chocopy.ast.Stmt.ReturnStmt;
import chocopy.ast.TypeAnnotation;
import chocopy.ast.TypeAnnotation.ClassType;
import chocopy.ast.TypeAnnotation.ListType;
import chocopy.semantic.Symbol.ClassName;
import chocopy.semantic.Symbol.Function;
import chocopy.semantic.Symbol.Variable;
import chocopy.types.FuncType;
import chocopy.types.ValueType;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * First pass: builds the class hierarchy and the scopes, and checks every rule
 * that does not depend on the types of expressions.
 *
 * <p>All names of a scope are declared before any body inside it is visited, so
 * functions may refer to names that appear later in the file.
 */
final class DeclarationAnalyzer {
    private final Annotations annotations;
    private final ClassTable classes = new ClassTable();
    private final Scope globals = new Scope(null);
    private final Map<FuncDef, Scope> functions = new IdentityHashMap<>();

    DeclarationAnalyzer(Annotations annotations) {
        this.annotations = annotations;
        for (String name : List.of("object", "int", "str", "bool")) {
            globals.declare(name, new ClassName(classes.find(name)));
        }
        declareBuiltin("print", List.of(ValueType.OBJECT), ValueType.NONE);
        declareBuiltin("input", List.of(), ValueType.STR);
        declareBuiltin("len", List.of(ValueType.OBJECT), ValueType.INT);
    }

    private void declareBuiltin(String name, List<ValueType> parameters, ValueType result) {
        globals.declare(name, new Function(new FuncType(parameters, result)));
    }

    Declarations analyze(Program program) {
        List<Declaration> accepted = new ArrayList<>();
        for (Declaration declaration : program.declarations()) {
            if (declareGlobal(declaration)) {
                accepted.add(declaration);
            }
        }
        for (Declaration declaration : accepted) {
            switch (declaration) {
                case ClassDef classDef -> members(classDef);
                case FuncDef function -> function(function, globals);
                case VarDef variable -> checkAnnotation(variable.var().type());
                case GlobalDecl ignored -> { }
                case NonLocalDecl ignored -> { }
            }
        }
        return new Declarations(classes, globals, functions);
    }

    /** Adds a top-level name. Returns false if the name is already taken. */
    private boolean declareGlobal(Declaration declaration) {
        Identifier name = switch (declaration) {
            case ClassDef classDef -> classDef.name();
            case FuncDef function -> function.name();
            case VarDef variable -> variable.var().identifier();
            case GlobalDecl global -> global.variable();
            case NonLocalDecl nonLocal -> nonLocal.variable();
        };
        if (globals.own(name.name()) != null) {
            duplicate(name);
            return false;
        }
        switch (declaration) {
            case ClassDef classDef -> globals.declare(name.name(),
                    new ClassName(classes.add(name.name(), superClass(classDef))));
            case FuncDef function -> globals.declare(name.name(), new Function(signature(function)));
            case VarDef variable -> globals.declare(name.name(), variable(variable.var()));
            // The grammar allows these inside functions only.
            case GlobalDecl ignored -> { }
            case NonLocalDecl ignored -> { }
        }
        return true;
    }

    /** The class to inherit from; {@code object} if the named one cannot be used. */
    private ClassInfo superClass(ClassDef classDef) {
        Identifier name = classDef.superClass();
        Symbol symbol = globals.own(name.name());
        String problem = null;
        if (symbol == null) {
            problem = "Super-class not defined: ";
        } else if (!(symbol instanceof ClassName)) {
            problem = "Super-class must be a class: ";
        } else if (new ValueType.ClassValueType(name.name()).isPrimitive()) {
            problem = "Cannot extend special class: ";
        }
        if (problem != null) {
            annotations.report(name, problem + name.name());
            return classes.find("object");
        }
        return ((ClassName) symbol).info();
    }

    private void members(ClassDef classDef) {
        ClassInfo info = ((ClassName) globals.own(classDef.name().name())).info();
        for (Declaration member : classDef.declarations()) {
            if (member instanceof VarDef variable) {
                attribute(info, variable.var());
            } else if (member instanceof FuncDef method) {
                method(info, method);
            }
        }
    }

    private void attribute(ClassInfo info, TypedVar attribute) {
        Identifier name = attribute.identifier();
        checkAnnotation(attribute.type());
        if (info.declares(name.name())) {
            duplicate(name);
        } else if (info.parent().attribute(name.name()) != null
                || info.parent().method(name.name()) != null) {
            redefinedAttribute(name);
        } else {
            info.addAttribute(name.name(), Types.of(attribute.type()));
        }
    }

    private void method(ClassInfo info, FuncDef method) {
        Identifier name = method.name();
        FuncType signature = signature(method);
        if (info.declares(name.name())) {
            duplicate(name);
        } else if (signature.parameters().isEmpty() || !signature.parameters().get(0)
                .equals(new ValueType.ClassValueType(info.name()))) {
            annotations.report(name, "First parameter of the following method must be of the "
                    + "enclosing class: " + name.name());
        } else if (info.parent().attribute(name.name()) != null) {
            redefinedAttribute(name);
        } else {
            FuncType inherited = info.parent().method(name.name());
            if (inherited != null && !sameSignature(signature, inherited)) {
                annotations.report(name,
                        "Method overridden with different type signature: " + name.name());
            }
            info.addMethod(name.name(), signature);
        }
        function(method, globals);
    }

    /** Signatures match if they agree apart from the receiver, the first parameter. */
    private static boolean sameSignature(FuncType a, FuncType b) {
        return a.returnType().equals(b.returnType())
                && a.parameters().subList(1, a.parameters().size())
                        .equals(b.parameters().subList(1, b.parameters().size()));
    }

    /** Builds the scope of a function or method and then of the functions inside it. */
    private void function(FuncDef function, Scope parent) {
        Scope scope = new Scope(parent);
        functions.put(function, scope);

        for (TypedVar parameter : function.params()) {
            checkAnnotation(parameter.type());
            declareLocal(scope, parameter.identifier(), variable(parameter));
        }
        checkAnnotation(function.returnType());

        for (Declaration declaration : function.declarations()) {
            switch (declaration) {
                case VarDef variable -> {
                    checkAnnotation(variable.var().type());
                    declareLocal(scope, variable.var().identifier(), variable(variable.var()));
                }
                case FuncDef nested -> declareLocal(
                        scope, nested.name(), new Function(signature(nested)));
                case GlobalDecl global -> declareGlobalReference(scope, global.variable());
                case NonLocalDecl nonLocal -> declareNonLocalReference(scope, nonLocal.variable());
                // The grammar does not allow classes inside functions.
                case ClassDef ignored -> { }
            }
        }
        for (Declaration declaration : function.declarations()) {
            if (declaration instanceof FuncDef nested) {
                function(nested, scope);
            }
        }

        if (Types.of(function.returnType()).isPrimitive() && !alwaysReturns(function.statements())) {
            annotations.report(function.name(), "All paths in this function/method must have "
                    + "a return statement: " + function.name().name());
        }
    }

    private void declareLocal(Scope scope, Identifier name, Symbol symbol) {
        if (globals.own(name.name()) instanceof ClassName) {
            annotations.report(name, "Cannot shadow class name: " + name.name());
        } else if (scope.own(name.name()) != null) {
            duplicate(name);
        } else {
            scope.declare(name.name(), symbol);
        }
    }

    private void declareGlobalReference(Scope scope, Identifier name) {
        if (globals.own(name.name()) instanceof Variable variable) {
            shareVariable(scope, name, variable);
        } else {
            annotations.report(name, "Not a global variable: " + name.name());
        }
    }

    private void declareNonLocalReference(Scope scope, Identifier name) {
        Symbol symbol = null;
        for (Scope s = scope.parent(); s != globals && symbol == null; s = s.parent()) {
            symbol = s.own(name.name());
        }
        // A name the outer function declared global is still a global, not a nonlocal.
        if (symbol instanceof Variable variable && symbol != globals.own(name.name())) {
            shareVariable(scope, name, variable);
        } else {
            annotations.report(name, "Not a nonlocal variable: " + name.name());
        }
    }

    private void shareVariable(Scope scope, Identifier name, Variable variable) {
        if (scope.own(name.name()) != null) {
            duplicate(name);
        } else {
            scope.declare(name.name(), variable);
        }
    }

    private static Variable variable(TypedVar typed) {
        return new Variable(Types.of(typed.type()));
    }

    private static FuncType signature(FuncDef function) {
        List<ValueType> parameters = function.params().stream()
                .map(parameter -> Types.of(parameter.type()))
                .toList();
        return new FuncType(parameters, Types.of(function.returnType()));
    }

    private void checkAnnotation(TypeAnnotation annotation) {
        switch (annotation) {
            case ListType list -> checkAnnotation(list.elementType());
            case ClassType type -> {
                boolean known = type.className().equals("<None>") || isClass(type.className());
                if (!known) {
                    annotations.report(type, "Invalid type annotation; there is no class named: "
                            + type.className());
                }
            }
        }
    }

    /** Classes may be named in annotations before their definition. */
    private boolean isClass(String name) {
        return globals.own(name) instanceof ClassName;
    }

    /** A loop may run zero times, so only return statements and if/else count. */
    private static boolean alwaysReturns(List<Stmt> statements) {
        return statements.stream().anyMatch(statement -> statement instanceof ReturnStmt
                || statement instanceof IfStmt branch
                && alwaysReturns(branch.thenBody()) && alwaysReturns(branch.elseBody()));
    }

    private void duplicate(Identifier name) {
        annotations.report(name,
                "Duplicate declaration of identifier in same scope: " + name.name());
    }

    private void redefinedAttribute(Identifier name) {
        annotations.report(name, "Cannot re-define attribute: " + name.name());
    }
}
