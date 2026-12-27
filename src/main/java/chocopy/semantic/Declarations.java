package chocopy.semantic;

import chocopy.ast.Declaration.FuncDef;

import java.util.Map;

/**
 * Result of the first pass, needed by the second.
 *
 * @param classes   the class hierarchy
 * @param globals   the top-level scope
 * @param functions the scope of each function and method, by node identity
 */
record Declarations(ClassTable classes, Scope globals, Map<FuncDef, Scope> functions) {
}
