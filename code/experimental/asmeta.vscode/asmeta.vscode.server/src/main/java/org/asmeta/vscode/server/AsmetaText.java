package org.asmeta.vscode.server;

/** Positions of words and paths inside a line of AsmetaL text. Pure functions: no LSP, no files. */
final class AsmetaText {

    private AsmetaText() {}

    /** The identifier around character (letters, digits, '_' and the '$' of variables), or "". */
    static String wordAt(String lineText, int character) {
        int start = Math.min(character, lineText.length());
        int end = start;
        while (start > 0 && isWordChar(lineText.charAt(start - 1))) start--;
        while (end < lineText.length() && isWordChar(lineText.charAt(end))) end++;
        return lineText.substring(start, end);
    }

    /** Length of the word starting at column, so the whole token is underlined; at least 1. */
    static int wordLength(String lineText, int column) {
        int end = column;
        while (end < lineText.length() && isWordChar(lineText.charAt(end))) end++;
        return Math.max(end - column, 1);
    }

    /** Length of the text from column to the next blank (an import path); at least 1. */
    static int pathLength(String lineText, int column) {
        int end = column;
        while (end < lineText.length() && !Character.isWhitespace(lineText.charAt(end))) end++;
        return Math.max(end - column, 1);
    }

    private static boolean isWordChar(char c) {
        return Character.isLetterOrDigit(c) || c == '_' || c == '$';
    }
}
