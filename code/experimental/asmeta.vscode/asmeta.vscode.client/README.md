# AsmetaL for VS Code

Language support for [AsmetaL](https://asmeta.github.io/), the language of the ASMETA framework for Abstract State Machines.

## Features

- **Syntax highlighting.** Keywords, operators and identifier kinds (domains, enum constants, rules, invariants) are generated from the ASMETA reference grammar (`ASMParser.jj`), so they follow the language as it evolves.
- **Error checking.** Files are checked by the official ASMETA parser; errors are underlined in the editor and listed in the Problems panel.
- **Editing support.** Comment toggling, bracket matching and auto-closing pairs.

## Requirements

- **Java 21 or later.** The extension looks for it in the `asmetal.java.home` setting, then in `JAVA_HOME`, then on the `PATH`.

## Usage notes

- Files are checked when they are **opened and saved**, because the ASMETA parser reads files from disk. To see errors while typing, enable **File > Auto Save** with the `afterDelay` mode.
- The parser stops at the **first error** in a file, so errors are reported one at a time.

## Settings

| Setting | Description |
| --- | --- |
| `asmetal.java.home` | Folder of the JDK used to run the language server. If empty, `JAVA_HOME` and then the `java` on the `PATH` are used. |
