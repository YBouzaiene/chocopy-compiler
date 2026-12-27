# ChocoPy compiler

A small compiler for ChocoPy, a statically typed subset of Python, written in
Java. It is built in three stages:

| Stage | Input → output | Status |
| --- | --- | --- |
| 1. Lexing and parsing | source → syntax tree as JSON | done |
| 2. Semantic analysis | syntax tree → typed syntax tree and errors | planned |
| 3. Code generation | typed syntax tree → RISC-V assembly | planned |

Implements the ChocoPy language designed at UC Berkeley (https://chocopy.org).

## Build, run, test

Requires JDK 21 and Maven 3.8 or newer. There are no runtime dependencies.

```bash
mvn package                                        # build and test
java -jar target/chocopy.jar ast program.py        # print the syntax tree
mvn test -Dsuite=/path/to/programs                 # also check an external suite
```

An external suite is any directory tree of `x.py` files with the expected tree in
`x.py.ast`. For programs with syntax errors only the errors are compared.

The exit code is `0` on success, `1` if the program has errors and `2` for a
usage or file problem. Errors are also printed to standard error.

## Stage 1: lexing and parsing

```
source ──► Lexer ──► tokens ──► Parser ──► AST ──► AstJson ──► JSON
```

| Package | Contents |
| --- | --- |
| `chocopy.lexer` | hand-written scanner; turns indentation into `INDENT`/`DEDENT` |
| `chocopy.parser` | recursive descent: statements in `Parser`, precedence levels in `ExpressionParser` |
| `chocopy.ast` | one immutable record per node kind, grouped by sealed interfaces |
| `chocopy.json` | writes any node; record names and components become JSON keys |

Design notes:

- **No generator tools.** The grammar is small enough that hand-written code is
  the easiest thing to read and debug.
- **The lexer never fails.** Unreadable input becomes an `UNRECOGNIZED` token,
  so every problem is reported in one place, the parser.
- **Error recovery** is line based: record the first bad token, skip the rest of
  the line, carry on. If that line opened a block, its lines are still parsed.
- **Locations** are `[first line, first column, last line, last column]`.

## Example

```python
x: int = 1
print(x + 2)
```

The tree for the second line (locations shortened here to one line each):

```json
{
  "kind": "ExprStmt",
  "location": [2, 1, 2, 12],
  "expr": {
    "kind": "CallExpr",
    "location": [2, 1, 2, 12],
    "function": { "kind": "Identifier", "location": [2, 1, 2, 5], "name": "print" },
    "args": [ {
      "kind": "BinaryExpr",
      "location": [2, 7, 2, 11],
      "left": { "kind": "Identifier", "location": [2, 7, 2, 7], "name": "x" },
      "operator": "+",
      "right": { "kind": "IntegerLiteral", "location": [2, 11, 2, 11], "value": 2 }
    } ]
  }
}
```

For [`examples/syntax_errors.py`](examples/syntax_errors.py) the compiler reports:

```
examples/syntax_errors.py:4:14: Parse error near token IDENTIFIER: int
examples/syntax_errors.py:7:1: Parse error near token DEDENT:
examples/syntax_errors.py:7:8: Parse error near token NEWLINE:
examples/syntax_errors.py:9:10: Parse error near token TIMES: *
```

The second message follows from the first: the header of `broken` did not parse,
so the end of its indented body is unexpected.
