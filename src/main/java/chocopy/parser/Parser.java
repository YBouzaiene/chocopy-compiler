package chocopy.parser;

import chocopy.ast.Declaration;
import chocopy.ast.Declaration.ClassDef;
import chocopy.ast.Declaration.FuncDef;
import chocopy.ast.Declaration.GlobalDecl;
import chocopy.ast.Declaration.NonLocalDecl;
import chocopy.ast.Declaration.VarDef;
import chocopy.ast.Expr;
import chocopy.ast.Expr.Identifier;
import chocopy.ast.Expr.IndexExpr;
import chocopy.ast.Expr.Literal;
import chocopy.ast.Expr.MemberExpr;
import chocopy.ast.Location;
import chocopy.ast.Node;
import chocopy.ast.Node.CompilerError;
import chocopy.ast.Node.TypedVar;
import chocopy.ast.Program;
import chocopy.ast.Stmt;
import chocopy.ast.Stmt.AssignStmt;
import chocopy.ast.Stmt.ExprStmt;
import chocopy.ast.Stmt.ForStmt;
import chocopy.ast.Stmt.IfStmt;
import chocopy.ast.Stmt.ReturnStmt;
import chocopy.ast.Stmt.WhileStmt;
import chocopy.ast.TypeAnnotation;
import chocopy.ast.TypeAnnotation.ClassType;
import chocopy.ast.TypeAnnotation.ListType;
import chocopy.lexer.Lexer;
import chocopy.lexer.Token;
import chocopy.lexer.TokenType;

import java.util.ArrayList;
import java.util.List;

/**
 * Recursive descent parser for declarations and statements.
 *
 * <p>Errors are collected, not thrown to the caller. When a line does not
 * parse, the parser records the offending token, skips the rest of that line and
 * continues with the next declaration or statement.
 */
public final class Parser {

    /** Where a run of declarations and statements appears. */
    private enum Scope { PROGRAM, CLASS, FUNCTION, BLOCK }

    /** The items found in one scope, in source order. */
    private static final class Body {
        final List<Declaration> declarations = new ArrayList<>();
        final List<Stmt> statements = new ArrayList<>();
        Location first;
        Location last;
        /** Also true for {@code pass}, which adds nothing to {@code statements}. */
        boolean hasStatement;
    }

    private final TokenStream tokens;
    private final ExpressionParser expressions;
    private final List<CompilerError> errors = new ArrayList<>();

    private Parser(String source) {
        tokens = new TokenStream(Lexer.tokenize(source));
        expressions = new ExpressionParser(tokens);
    }

    /** Parses a whole program. Syntax errors are listed in {@code Program.errors}. */
    public static Program parse(String source) {
        return new Parser(source).program();
    }

    private Program program() {
        Body body = body(Scope.PROGRAM);
        Location location = body.first == null
                ? Location.NONE
                : Location.spanning(body.first, body.last);
        return new Program(location, body.declarations, body.statements,
                new Node.Errors(Location.NONE, errors));
    }

    /**
     * Parses items until the block closes (or the file ends). Declarations must
     * come before statements.
     */
    private Body body(Scope scope) {
        Body body = new Body();
        boolean declarationsAllowed = scope != Scope.BLOCK;
        // Indented blocks left behind by a header line that failed to parse.
        int strayBlocks = 0;

        while (!tokens.at(TokenType.EOF)) {
            if (tokens.at(TokenType.DEDENT) && scope != Scope.PROGRAM) {
                if (strayBlocks == 0) {
                    break;
                }
                errors.add(new SyntaxError(tokens.advance()).toCompilerError());
                strayBlocks--;
                continue;
            }
            Token start = tokens.peek();
            try {
                if (declarationsAllowed && startsDeclaration(scope)) {
                    body.declarations.add(declaration(scope, body));
                } else if (scope == Scope.CLASS) {
                    // A name could still start a member, so the error is what follows it.
                    tokens.accept(TokenType.IDENTIFIER);
                    throw new SyntaxError(tokens.peek());
                } else {
                    declarationsAllowed = false;
                    Stmt statement = statement();
                    if (statement != null) {
                        body.statements.add(statement);
                    }
                    body.hasStatement = true;
                    extend(body, start, tokens.previousLocation());
                }
            } catch (SyntaxError error) {
                errors.add(error.toCompilerError());
                if (skipBrokenLine(error.token())) {
                    strayBlocks++;
                }
            }
        }
        return body;
    }

    /** Records that {@code body} now covers an item from {@code start} to {@code end}. */
    private static void extend(Body body, Token start, Location end) {
        if (body.first == null) {
            body.first = start.location();
        }
        body.last = end;
    }

    /**
     * Error recovery: discards tokens up to the end of the line.
     *
     * @return true if an indented block followed, whose lines are still to be parsed
     */
    private boolean skipBrokenLine(Token failed) {
        if (failed.type() == TokenType.DEDENT) {
            tokens.accept(TokenType.DEDENT);
            return false;
        }
        while (!tokens.at(TokenType.EOF) && tokens.advance().type() != TokenType.NEWLINE) {
            // keep discarding
        }
        return tokens.accept(TokenType.INDENT);
    }

    private boolean startsDeclaration(Scope scope) {
        return switch (tokens.peek().type()) {
            case CLASS -> scope == Scope.PROGRAM;
            case DEF -> true;
            case GLOBAL, NONLOCAL -> scope == Scope.FUNCTION;
            case IDENTIFIER -> tokens.peekIs(1, TokenType.COLON);
            default -> false;
        };
    }

    /**
     * Parses one declaration and records how far it reaches. A class or function
     * reaches to the end of its body including nested closing tokens, which is
     * further than the location of the node itself.
     */
    private Declaration declaration(Scope scope, Body body) {
        Token start = tokens.peek();
        Declaration declaration = switch (start.type()) {
            case CLASS -> classDefinition();
            case DEF -> functionDefinition();
            case GLOBAL -> {
                tokens.advance();
                Identifier name = expressions.identifier();
                GlobalDecl global = new GlobalDecl(tokens.since(start), name);
                tokens.expect(TokenType.NEWLINE);
                yield global;
            }
            case NONLOCAL -> {
                tokens.advance();
                Identifier name = expressions.identifier();
                NonLocalDecl nonLocal = new NonLocalDecl(tokens.since(start), name);
                tokens.expect(TokenType.NEWLINE);
                yield nonLocal;
            }
            default -> variableDefinition();
        };
        extend(body, start, tokens.previousLocation());
        return declaration;
    }

    private VarDef variableDefinition() {
        Token start = tokens.peek();
        TypedVar variable = typedVariable();
        tokens.expect(TokenType.EQ);
        Literal value = expressions.literal();
        VarDef definition = new VarDef(tokens.since(start), variable, value);
        tokens.expect(TokenType.NEWLINE);
        return definition;
    }

    private TypedVar typedVariable() {
        Token start = tokens.peek();
        Identifier name = expressions.identifier();
        tokens.expect(TokenType.COLON);
        TypeAnnotation type = type();
        return new TypedVar(tokens.since(start), name, type);
    }

    private TypeAnnotation type() {
        Token start = tokens.advance();
        switch (start.type()) {
            case IDENTIFIER, IDSTRING -> {
                return new ClassType(start.location(), start.text());
            }
            case LINDEX -> {
                TypeAnnotation element = type();
                tokens.expect(TokenType.RINDEX);
                return new ListType(tokens.since(start), element);
            }
            default -> throw new SyntaxError(start);
        }
    }

    private ClassDef classDefinition() {
        Token start = tokens.expect(TokenType.CLASS);
        Identifier name = expressions.identifier();
        tokens.expect(TokenType.LPAREN);
        Identifier superClass = expressions.identifier();
        tokens.expect(TokenType.RPAREN);
        openBlock();

        List<Declaration> members = new ArrayList<>();
        if (tokens.accept(TokenType.PASS)) {
            tokens.expect(TokenType.NEWLINE);
        } else {
            members = body(Scope.CLASS).declarations;
        }
        Location location = tokens.since(start);
        tokens.expect(TokenType.DEDENT);
        return new ClassDef(location, name, superClass, members);
    }

    private FuncDef functionDefinition() {
        Token start = tokens.expect(TokenType.DEF);
        Identifier name = expressions.identifier();
        tokens.expect(TokenType.LPAREN);
        List<TypedVar> parameters = new ArrayList<>();
        if (!tokens.accept(TokenType.RPAREN)) {
            do {
                parameters.add(typedVariable());
            } while (tokens.accept(TokenType.COMMA));
            tokens.expect(TokenType.RPAREN);
        }
        TypeAnnotation returnType = returnType();
        openBlock();

        int errorsBefore = errors.size();
        Body body = body(Scope.FUNCTION);
        // A function needs at least one statement after its declarations.
        if (!body.hasStatement && errors.size() == errorsBefore) {
            errors.add(new SyntaxError(tokens.peek()).toCompilerError());
        }
        Location location = tokens.since(start);
        tokens.expect(TokenType.DEDENT);
        return new FuncDef(location, name, parameters, returnType,
                body.declarations, body.statements);
    }

    /** A missing return type is represented by the class name {@code <None>}. */
    private TypeAnnotation returnType() {
        if (tokens.accept(TokenType.ARROW)) {
            return type();
        }
        return new ClassType(tokens.peek().location(), "<None>");
    }

    /** The {@code : NEWLINE INDENT} that starts every indented block. */
    private void openBlock() {
        tokens.expect(TokenType.COLON);
        tokens.expect(TokenType.NEWLINE);
        tokens.expect(TokenType.INDENT);
    }

    private List<Stmt> block() {
        openBlock();
        List<Stmt> statements = body(Scope.BLOCK).statements;
        tokens.expect(TokenType.DEDENT);
        return statements;
    }

    /** Returns null for {@code pass}. */
    private Stmt statement() {
        Token start = tokens.peek();
        switch (start.type()) {
            case PASS -> {
                tokens.advance();
                tokens.expect(TokenType.NEWLINE);
                return null;
            }
            case IF -> {
                return ifStatement();
            }
            case WHILE -> {
                tokens.advance();
                Expr condition = expressions.expression();
                List<Stmt> body = block();
                return new WhileStmt(tokens.since(start), condition, body);
            }
            case FOR -> {
                tokens.advance();
                Identifier variable = expressions.identifier();
                tokens.expect(TokenType.IN);
                Expr iterable = expressions.expression();
                List<Stmt> body = block();
                return new ForStmt(tokens.since(start), variable, iterable, body);
            }
            case RETURN -> {
                tokens.advance();
                Expr value = tokens.at(TokenType.NEWLINE) ? null : expressions.expression();
                ReturnStmt statement = new ReturnStmt(tokens.since(start), value);
                tokens.expect(TokenType.NEWLINE);
                return statement;
            }
            default -> {
                return simpleStatement();
            }
        }
    }

    /** Parses from {@code if} or {@code elif} through any following branches. */
    private IfStmt ifStatement() {
        Token start = tokens.advance();
        Expr condition = expressions.expression();
        List<Stmt> thenBody = block();
        List<Stmt> elseBody = new ArrayList<>();
        if (tokens.at(TokenType.ELIF)) {
            elseBody.add(ifStatement());
        } else if (tokens.accept(TokenType.ELSE)) {
            elseBody = block();
        }
        return new IfStmt(tokens.since(start), condition, thenBody, elseBody);
    }

    /** An assignment or a bare expression. */
    private Stmt simpleStatement() {
        Token start = tokens.peek();
        List<Expr> targets = new ArrayList<>();
        Expr value = expressions.expression();
        boolean parenthesised = start.type() == TokenType.LPAREN;
        while (tokens.at(TokenType.EQ)) {
            if (!isAssignable(value, parenthesised)) {
                throw new SyntaxError(tokens.peek());
            }
            tokens.advance();
            targets.add(value);
            parenthesised = tokens.at(TokenType.LPAREN);
            value = expressions.expression();
        }
        Stmt statement = targets.isEmpty()
                ? new ExprStmt(tokens.since(start), value)
                : new AssignStmt(tokens.since(start), targets, value);
        tokens.expect(TokenType.NEWLINE);
        return statement;
    }

    /** {@code (x) = 1} is rejected, while {@code (x)[0] = 1} is an index assignment. */
    private boolean isAssignable(Expr target, boolean parenthesised) {
        if (target instanceof Identifier) {
            return !parenthesised;
        }
        return target instanceof IndexExpr || target instanceof MemberExpr;
    }
}
