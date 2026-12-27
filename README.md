# ChocoPy compiler

A compiler for ChocoPy, a statically typed subset of Python, that produces RISC-V assembly and ships its own runtime.

[![Java 21](https://img.shields.io/badge/Java-21-blue.svg)](pom.xml)
[![Maven 3.8+](https://img.shields.io/badge/Maven-3.8%2B-blue.svg)](pom.xml)

**[Slides (PDF)](docs/slides/slides.pdf)** · **[Example program](examples/greet.py)** · **[ChocoPy](https://chocopy.org)**

![Title slide](docs/slides/preview-01.png)

![Slide: the pipeline from source to assembly](docs/slides/preview-04.png)

![Slide: code generation](docs/slides/preview-08.png)

![Slide: test results](docs/slides/preview-12.png)

## What and why

A compiler is easiest to understand when every step can be read on its own. This one goes the whole way, from source text to a running program, in small passes written by hand: classes, inheritance, nested functions, lists and strings are all supported.

It is written in Java and turns a program into RISC-V (RV32IM) assembly that runs on the Venus simulator.

## Architecture

```text
 program.py
      |
      v
 Lexer, Parser ................ syntax tree            (ast)
      |
      v
 DeclarationAnalyzer
 TypeChecker .................. typed tree and errors  (check)
      |
      v
 CodeGenerator + runtime.s .... RISC-V assembly        (compile)
      |
      v
 Venus simulator .............. output
```

| Stage | Input → output |
| --- | --- |
| 1. Lexing and parsing | source → syntax tree as JSON |
| 2. Semantic analysis | syntax tree → typed syntax tree and errors |
| 3. Code generation | typed syntax tree → RISC-V assembly |

## The three stages

### Stage 1: lexing and parsing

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

### Stage 2: semantic analysis

```
AST ──► DeclarationAnalyzer ──► classes and scopes ──► TypeChecker ──► types and errors
```

| Class (in `chocopy.semantic`) | Role |
| --- | --- |
| `DeclarationAnalyzer` | builds classes and scopes; checks names, inheritance, returns |
| `TypeChecker` | checks initial values and statements |
| `ExpressionChecker` | infers the type of every expression |
| `ClassTable` | assignability and join over the class hierarchy |
| `Annotations` | inferred types and error messages, kept beside the tree |

Design notes:

- **Two passes.** All names of a scope are declared before its bodies are
  visited, so forward references work. Types are only checked if the
  declarations are sound.
- **The tree is not modified.** Results are stored in a map keyed by node, and
  merged into the JSON when it is written.
- **One error per node, and a sensible type anyway.** `1 + "a"` is still an
  `int`, so one mistake does not set off a chain of others.

### Stage 3: code generation

```
typed AST ──► CodeGenerator ──► data + main + functions + runtime.s ──► assembly
```

| In `chocopy.codegen` | Role |
| --- | --- |
| `CodeGenerator` | lays out the program: globals, classes, `main`, functions |
| `FunctionCompiler` | stack frames, parameters and locals |
| `StatementCompiler` | assignments, `if`, `while`, `for`, `return` |
| `ExpressionCompiler` | expressions; the result is always left in `a0` |
| `ClassLayout` | attribute offsets, dispatch tables and prototypes |
| `DataSection` | constants, prototypes, global variables |
| `resources/chocopy/runtime.s` | allocator, `print`, `len`, `input`, strings, lists, errors |

Design notes:

- **A stack machine.** Temporaries are pushed on the stack. There is no register
  allocation, which keeps every construct a short, local piece of code.
- **Objects** are a header (type tag, size in words, dispatch table) followed by
  the attributes; `None` is address 0. A subclass only appends attributes and
  methods, so offsets stay valid for subclasses.
- **`int` and `bool` are plain words.** They are wrapped into objects only where
  an `object` is expected, such as the argument of `print`.
- **Nested functions** receive a static link to the frame of the enclosing
  function and follow these links to reach its variables.
- **Memory** is a 32 MiB heap that only grows. There is no garbage collector.
- **Run-time errors** print a message and exit with a code:

| Code | Message |
| --- | --- |
| 1 | Invalid argument (`print` or `len`) |
| 2 | Division by zero |
| 3 | Index out of bounds |
| 4 | Operation on None |
| 5 | Out of memory |

Calling convention, as seen by the called function:

```
fp + 4n      static link (nested functions only)
fp + 4(n-1)  first argument
fp + 0       last argument
fp - 4       return address
fp - 8       caller's frame pointer
fp - 12      first local variable, the others below it
```

## A complete example

[`examples/greet.py`](examples/greet.py):

```python
class Greeter(object):
    greeting: str = "Hello, "

    def greet(self: "Greeter", name: str) -> str:
        return self.greeting + name

def factorial(n: int) -> int:
    if n <= 1:
        return 1
    return n * factorial(n - 1)

name: str = ""
greeter: Greeter = None

greeter = Greeter()
for name in ["Ada", "Alan"]:
    print(greeter.greet(name))
print(factorial(5))
```

**Typed tree** (`check`): the expression `n * factorial(n - 1)`, without
locations and with types written as `"int"` for brevity:

```json
{ "kind": "BinaryExpr", "inferredType": "int", "operator": "*",
  "left":  { "kind": "Identifier", "inferredType": "int", "name": "n" },
  "right": { "kind": "CallExpr", "inferredType": "int",
             "function": { "kind": "Identifier", "name": "factorial" },
             "args": [ { "kind": "BinaryExpr", "inferredType": "int", "operator": "-" } ] } }
```

**Assembly** (`compile`): the same line in `$factorial`, with comments added
here:

```asm
    lw a0, 0(fp)          # n
    addi sp, sp, -4       # push it
    sw a0, 0(sp)
    lw a0, 0(fp)          # n - 1
    addi sp, sp, -4
    sw a0, 0(sp)
    li a0, 1
    lw t1, 0(sp)
    addi sp, sp, 4
    sub a0, t1, a0
    addi sp, sp, -4       # push the argument
    sw a0, 0(sp)
    jal ra, $factorial
    addi sp, sp, 4        # pop the argument
    lw t1, 0(sp)          # pop n
    addi sp, sp, 4
    mul a0, t1, a0
    j label_7             # return
```

**Output:**

```
Hello, Ada
Hello, Alan
120
```

## Errors

For [`examples/type_errors.py`](examples/type_errors.py), `check` reports:

```
examples/type_errors.py:13:9: Expected type `int`; got type `str` in parameter 1
examples/type_errors.py:14:9: Cannot apply operator `+` on types `str` and `int`
examples/type_errors.py:15:1: There is no method named `reset` in class `Counter`
examples/type_errors.py:16:1: Condition expression cannot be of type `int`
examples/type_errors.py:17:11: Index is of non-integer type `bool`
```

For [`examples/syntax_errors.py`](examples/syntax_errors.py) the parser reports:

```
examples/syntax_errors.py:4:14: Parse error near token IDENTIFIER: int
examples/syntax_errors.py:7:1: Parse error near token DEDENT:
examples/syntax_errors.py:7:8: Parse error near token NEWLINE:
examples/syntax_errors.py:9:10: Parse error near token TIMES: *
```

The second message follows from the first: the header of `broken` did not parse,
so the end of its indented body is unexpected.

## Test results

130 unit tests cover the lexer, the parser, the semantic checks and the behaviour
of compiled programs. Against an external suite of example programs:

| Check | Passing |
| --- | --- |
| Syntax trees | 95 of 95 |
| Typed trees of valid programs | 110 of 110 |
| Errors of invalid programs | 36 of 36 |
| Output of compiled programs | 80 of 80 |
| Output of larger programs | 5 of 5 |

The first three counts include the programs in [`examples/`](examples/).

## Install and test

Requires JDK 21 and Maven 3.8 or newer. The compiler has no runtime
dependencies; the tests use JUnit, Jackson and the Venus simulator, which Maven
downloads.

```bash
mvn package                                            # build and test
java -jar target/chocopy.jar ast program.py            # print the syntax tree
java -jar target/chocopy.jar check program.py          # print the typed tree
java -jar target/chocopy.jar compile program.py        # print the assembly
mvn -q test-compile exec:java -Dexec.args=program.py   # compile and run
mvn test -Dsuite=/path/to/programs                     # also test an external suite
```

The exit code of the jar is `0` on success, `1` if the program has errors and
`2` for a usage or file problem. Errors are also printed to standard error.

An external suite is any directory tree of `x.py` files with the expected
results next to them:

| File | Checked |
| --- | --- |
| `x.py.ast` | syntax tree |
| `x.py.ast.typed` | typed tree; for an invalid program, its errors |
| `x.py.out` or `x.py.ast.typed.s.result` | what the compiled program prints |
| `x.py.in` | input for the compiled program |

## Repository layout

```text
src/main/java/chocopy/              command line entry point (Main)
src/main/java/chocopy/lexer/        scanner
src/main/java/chocopy/parser/       recursive descent parser
src/main/java/chocopy/ast/          syntax tree records
src/main/java/chocopy/json/         JSON writer for the trees
src/main/java/chocopy/types/        value and function types
src/main/java/chocopy/semantic/     declarations, scopes, type checking
src/main/java/chocopy/codegen/      RISC-V code generation
src/main/resources/chocopy/         runtime.s
src/test/java/chocopy/              unit tests, suite tests, program runner
examples/                           example programs with expected results
docs/slides/                        presentation, source, PDF and previews
```

## Limitations

- No garbage collection: a long-running program that keeps allocating ends with
  `Out of memory`.
- No optimisation and no register allocation.
- A function with about 500 or more parameters or local variables, or a class
  with that many attributes, exceeds the offsets of `lw`/`sw` and does not
  assemble.
- Very deep recursion is not detected.
- Integer overflow wraps around.
- A program with syntax errors is not type checked.
- The assembly uses the system calls of the Venus simulator.

## Background

Implements the ChocoPy language designed at UC Berkeley (https://chocopy.org).
