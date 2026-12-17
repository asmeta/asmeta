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
  from `ASMParser.jj` by `scripts/generate-grammar.mjs`, so they follow the grammar. A new token the
  script cannot classify makes it fail instead of being silently ignored.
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
2. Open `asmeta.vscode.client` in VS Code and press F5. The first run builds the server.
3. Server tests: `mvn test` in `asmeta.vscode.server`.

## Design decisions

1. **`ASMParser.jj` is the single source of truth**, not `AsmetaL.xtext`, since the JavaCC grammar
   is the one all ASMETA tools use.
2. **The server is standalone**, outside the root build, so it does not change how ASMETA is built.
3. **Validation runs on open and save**, because the parser reads files from disk. Saving a file
   validates every open file again, so files that import it are updated too.
4. **The editor's text is synced in full** on every edit (only for hover and definition). Models are
   small (the largest in `asm_examples` is 63 KB); switching to incremental sync is a local change.
5. **Files are read like the parser reads them**: UTF-8, with invalid bytes replaced rather than
   rejected. 26 of the 865 models in `asm_examples` are not valid UTF-8 (e.g. Latin-1 comments).
6. **Only `.asm` is registered.** No `.asmeta` file exists in the repository, and `importFile`
   only accepts `.asm`.

## Known limitations

- One error at a time, and only after saving (see below).
- Completion and hover use the names of the last version of a file that parsed without errors.
- Imports are resolved relative to the importing file or as absolute paths; the parser's fallback
  relative to the JVM's working directory is not supported.
- No rename, find references, formatting or semantic highlighting yet.
- Invariants and CTL/LTL properties (`inv_x`, `ctlSpec_x`...) are highlighted, but have no hover,
  completion or go to definition. Their names are only declared, never used elsewhere in a model.
- `.asm` is also used by assembly-language extensions; users may need a `files.associations` setting.

## Parser behavior to discuss

- **No error recovery.** `setUpReadAsm` stops at the first exception, so a file with three errors
  shows them one by one. Would error recovery in `ASMParser.jj` be of interest?
- **Appended position.** The `catch (ParseException)` in `setUpReadAsm` appends the position of the
  last consumed token (`asmParser.token`), which for syntax errors is the token *before* the error
  (a stray `endpar` at 10:3 is reported at 9:9). `currentToken.next` would give the right one.
  The extension prefers JavaCC's own position.
- **`TokenMgrError`** (e.g. an invalid `#`) is not a `ParseException`, so it skips that `catch` and
  carries no appended position.
- **Import errors.** A missing module is reported as `has errors when importing null:import not found
  ...`, and nested imports produce one "has errors when importing" per level. The extension rewrites
  both into a short message.
- **Empty files** parse into an `AsmCollection` with no module, with no error.
- **Imported files left open.** `setUpReadAsm` closes the main file in a `finally`, but the parser
  created for each import (`new ASMParser(moduleFile, ...)`) is never closed. JavaCC closes the
  stream at the end of the file, so this only shows when an imported module has a syntax error:
  the parse stops before the end and the file stays open until garbage collection. On Windows,
  such a file cannot be renamed or deleted meanwhile.
- **Non-UTF-8 models** in `asm_examples` (26 files) may be worth converting.

## Open questions

- Where should the extension live in the repository? It is in `code/experimental` for now.
- Should it be published on the VS Code Marketplace, and under which publisher?
- A CI check that regenerates the grammar when `ASMParser.jj` changes.
