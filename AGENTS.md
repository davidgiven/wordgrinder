# Java conventions

- Use explicit types for local variables and lambda parameters whenever you would otherwise use `var`.
- Do not use `@NonNull` annotations.
- Do not use `Objects.requireNonNull` to enforce non-null contracts.
- List `Preconditions` checks as standalone, uncommented statements at the start of the method or constructor.
- Place Java tests under top-level `javatests/`, mirroring the package paths under `java/` (Bazel style).
- Use JUnit4 for Java tests, with a package-local `build.py` calling `build.junit4.junit4`, which compiles and runs them through a `test()` rule.
- In all Java build rules, including `javalibrary` and `junit4`, use a dictionary comprehension over an explicit list of relative Java source paths for `srcitems`, rather than `itemsof` globs. Use package paths as keys and build-file-relative source paths as values, even for a single source file.
- Divide code into logical paragraphs separated by blank lines, with a comment before each paragraph explaining its purpose.
- Prefer `/* ... */` block comments over `//` line comments.
- When porting Lua code, preserve the original comments wherever possible. Adapt references to match the Java code.
- Use British English in comments, documentation, and user-facing text.
- Run exactly one JUnit test class per `junit4()` invocation, using explicit source maps rather than `itemsof`.

# C and C++ conventions

- All C and C++ function prototypes must explicitly use `extern` or `static`.
