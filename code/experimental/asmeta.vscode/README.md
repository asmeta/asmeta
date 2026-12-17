# AsmetaL support for VS Code (experimental)

A VS Code extension for AsmetaL: syntax highlighting, error checking with the ASMETA parser,
completion, hover and go to definition. This README is for ASMETA maintainers; the user-facing
description is in [asmeta.vscode.client/README.md](asmeta.vscode.client/README.md).

| Folder | What it is |
| --- | --- |
| `asmeta.vscode.client` | The VS Code extension (TypeScript): grammar, editor settings, starts the server. |
| `asmeta.vscode.server` | A language server (Java, lsp4j) built on `asmeta.parser`. Standalone Maven project, not part of the root build. |

## How it works

- **Highlighting** is a TextMate grammar. Its keywords, operators and identifier kinds are generated
  from `ASMParser.jj` by `scripts/generate-grammar.mjs`, so they follow the grammar. Literals
  (numbers, strings, chars) and comments are written by hand in `syntaxes/asmetal.tmLanguage.json`,
  and the script lists those tokens: any other token it cannot classify makes it fail instead of
  being silently ignored.
  The section comments of the TOKEN blocks (`//for rules`, `/* INFIX OPERATORS */`...) are read
  by the script to choose the color of each keyword: renaming or removing one makes it fail with
  a message saying which.
- **Errors** come from `ASMParser.setUpReadAsm`, called directly. Its messages are cleaned up and
  positioned in the editor.
- **Names** (completion, hover) are read from the EMF model the parser returns.
- **Positions** of declarations (go to definition) come from the JavaCC lexer, because the model
  has no source positions.

## Build and run

1. Install the parser in the local Maven repository:
   - `mvn -N install` at the repository root (the `asmeta.all` parent POM, outside the `code/core` build);
   - `mvn -pl asmeta.parser/asmeta.parser -am -DskipTests install` in `code/core`.
2. Run `npm install` in `asmeta.vscode.client`, then open that folder in VS Code and press F5.
   F5 builds the server when its sources changed.
3. Server tests: `mvn test` in `asmeta.vscode.server`.

## Checked against asm_examples

All 865 models in `asm_examples` were run through the server: it agrees with the parser on every
file (738 valid, 127 with errors), and go to definition finds all 22,761 names declared in the
valid ones.

## Design decisions

1. **`ASMParser.jj` is the single source of truth**, not `AsmetaL.xtext`, since the JavaCC grammar
   is the one all ASMETA tools use.
2. **The server is standalone**, outside the root build, so it does not change how ASMETA is built.
3. **Validation runs on open and save**, because the parser reads files from disk. Saving a file
   validates every open file again, so files that import it are updated too.
4. **The editor's text is synced in full** on every edit (for hover, definition and the width of the
   underline; validation still reads the saved file). Models are
   small (the largest in `asm_examples` is 63 KB); switching to incremental sync is a local change.
5. **Files are read like the parser reads them**: UTF-8, with invalid bytes replaced rather than
   rejected. 26 of the 865 models in `asm_examples` are not valid UTF-8 (e.g. Latin-1 comments).
6. **Only `.asm` is registered.** No `.asmeta` file exists in the repository, and `importFile`
   only accepts `.asm`.

## Known limitations

- One error at a time, checked on open and save only (see below).
- Completion and hover use the names of the last version of a file that parsed without errors.
- Imports are resolved relative to the importing file or as absolute paths; the parser's fallback
  relative to the JVM's working directory is not supported.
- No rename, find references, formatting or semantic highlighting yet.
- Hover and go to definition also answer on words inside comments and strings (`// set n` shows `n`).
- Invariants and CTL/LTL properties (`inv_x`, `ctlSpec_x`...) are highlighted, but have no hover,
  completion or go to definition. Their names are only declared, never used elsewhere in a model.
- `.asm` is also used by assembly-language extensions; users may need a `files.associations` setting.

## Parser behavior to discuss

- **First error only.** `setUpReadAsm` stops at the first exception. This suits the batch tools
  (a model with one error is as unusable as one with ten) and keeps the grammar simple; we
  mention it only because an editor would benefit from showing several errors at once. Would
  error recovery in `ASMParser.jj` be of interest, or is stopping at the first error intended?
- **Appended position.** The `catch (ParseException)` in `setUpReadAsm` appends the position of the
  last consumed token (`asmParser.token`), which for syntax errors is the token *before* the error
  (a stray `endpar` at 10:3 is reported at 9:9). `currentToken.next` would give the right one.
  The extension prefers JavaCC's own position.
- **Import errors.** A missing module is reported as `has errors when importing null:import not found
  ...`, and nested imports produce one "has errors when importing" per level. The extension rewrites
  both into a short message.
- **Empty files** parse into an `AsmCollection` with no module, with no error.
- **Imported files left open.** `setUpReadAsm` closes the main file in a `finally`, but the parser
  created for each import (`new ASMParser(moduleFile, ...)`) is never closed. JavaCC closes the
  stream at the end of the file, so this only shows when an imported module has a syntax error:
  the parse stops before the end and the file stays open until garbage collection. On Windows,
  such a file cannot be renamed or deleted meanwhile.
- **A missing file hides its own error.** If the file given to `setUpReadAsm` does not exist (e.g.
  deleted while open in the editor) and no parse has run yet, the `finally` closes the static
  `asmParser`, which is still null: the `NullPointerException` replaces the file-not-found error.
  Checking `asmParser != null` in the `finally` would keep the real one.
- **Non-UTF-8 models** in `asm_examples` (26 files) may be worth converting.

## Open questions

- Where should the extension live in the repository? It is in `code/experimental` for now.
- Should it be published on the VS Code Marketplace, and under which publisher?
- A CI check that regenerates the grammar when `ASMParser.jj` changes.
