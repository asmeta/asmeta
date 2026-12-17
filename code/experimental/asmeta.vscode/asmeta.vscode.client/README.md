# AsmetaL for VS Code

Language support for [AsmetaL](https://asmeta.github.io/), the language of the ASMETA framework for Abstract State Machines.

## Features

- **Syntax highlighting.** Keywords, operators and identifier kinds (domains, enum constants, rules, invariants) are generated from the ASMETA reference grammar (`ASMParser.jj`), so they follow the language as it evolves.
- **Error checking.** Files are checked by the official ASMETA parser; errors are underlined in the editor and listed in the Problems panel. An error inside an imported module is shown on the `import` line, with a link to where it is in that module.
- **Completion.** Keywords, plus the domains, functions, rules and enum constants declared in the file and in the modules it imports.
- **Hover.** The declaration of the name under the mouse, and the module it comes from.
- **Go to definition.** Ctrl+click on a name opens its declaration, also inside imported modules such as the StandardLibrary.
- **Editing support.** Comment toggling, bracket matching and auto-closing pairs.

## Requirements

- **Java 21 or later.** The extension looks for it in the `asmetal.java.home` setting, then in `JAVA_HOME`, then on the `PATH`.

## Usage notes

- Files are checked when they are **opened and saved**, because the ASMETA parser reads files from disk. To see errors while typing, enable **File > Auto Save** with the `afterDelay` mode.
- Saving a file checks **all open files** again, so files that import it are updated too.
- The parser stops at the **first error** in a file, so errors are reported one at a time.
- Completion, hover and go to definition use the names of the **last version of the file that had no errors**. A newly declared name becomes available once the file is saved without errors.

## Files opened as Assembly

`.asm` is also the extension of assembly language. If an assembly extension is installed, `.asm` files may open as assembly instead of AsmetaL. To fix it, add this to your `settings.json`:

    "files.associations": { "*.asm": "asmetal" }

## Settings

| Setting | Description |
| --- | --- |
| `asmetal.java.home` | Folder of the JDK used to run the language server. If empty, `JAVA_HOME` and then the `java` on the `PATH` are used. After changing it, reload the window (**Developer: Reload Window**). |

## Development

The extension has two parts: this folder (the VS Code client, TypeScript) and `../asmeta.vscode.server` (the language server, Java and Maven, which uses the ASMETA parser).

- **Run:** run `npm install` once, then open this folder in VS Code and press F5. On the first run the server is built with Maven; after changing the server, run `npm run build-server`.
- **Test the server:** `mvn test` in `../asmeta.vscode.server`.
- **Grammar:** `syntaxes/asmetal.generated.json` is generated from `ASMParser.jj` by `npm run generate`, which F5 and packaging run automatically. Commit it with any change to the `.jj`.
- **Package:** `npm run package` builds the `.vsix`.
