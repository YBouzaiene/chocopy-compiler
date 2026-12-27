package chocopy.semantic;

import chocopy.ast.Node;
import chocopy.ast.Program;

/**
 * Semantic analysis of a syntactically valid program, in two passes:
 * declarations and scopes first, then types.
 */
public final class SemanticAnalyzer {
    private SemanticAnalyzer() {
    }

    /**
     * The outcome of analysis.
     *
     * @param program     the analysed tree, with all errors in {@code program.errors()}
     * @param annotations inferred types and per-node error messages
     */
    public record Result(Program program, Annotations annotations) {
    }

    public static Result analyze(Program program) {
        Annotations annotations = new Annotations();
        Declarations declarations = new DeclarationAnalyzer(annotations).analyze(program);
        // With broken declarations the types would be guesswork, so stop there.
        if (annotations.errors().isEmpty()) {
            new TypeChecker(annotations, declarations).check(program);
        }
        Program result = new Program(program.location(), program.declarations(),
                program.statements(),
                new Node.Errors(program.errors().location(), annotations.errors()));
        return new Result(result, annotations);
    }
}
