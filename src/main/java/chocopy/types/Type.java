package chocopy.types;

/**
 * The type of an expression or name.
 *
 * <p>Like syntax nodes, types are records: the simple class name is the "kind"
 * written to JSON and the components are the properties.
 */
public sealed interface Type permits ValueType, FuncType {
}
