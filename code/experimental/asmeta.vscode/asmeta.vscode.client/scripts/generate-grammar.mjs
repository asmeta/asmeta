// Generates syntaxes/asmetal.generated.json from ASMParser.jj, the ASMETA reference grammar.
//
// Extracted from the .jj:
//   - keywords: fixed-word tokens, scoped by the "//for ..." section they are declared in;
//   - symbolic operators: tokens in the "/* INFIX OPERATORS */" section;
//   - named operators (and, or, notin...): lexed as ID_FUNCTION and recognized
//     by the parser through LOOKAHEAD(... image.equals("...") ...);
//   - identifiers: the ID_* token regexes (domain, enum, rule...) translated from JavaCC;
//   - names after keywords that switch the lexer state (asm NAME, import PATH...),
//     using the token rules of that lexical state.
//
// Usage: node scripts/generate-grammar.mjs [path/to/ASMParser.jj]
import { readFileSync, writeFileSync } from 'node:fs';
import { dirname, resolve } from 'node:path';
import { fileURLToPath } from 'node:url';

const root = resolve(dirname(fileURLToPath(import.meta.url)), '..');
const jjPath = process.argv[2] ?? resolve(root,
  '../../../core/asmeta.parser/asmeta.parser/src/org/asmeta/parser/ASMParser.jj');
const outPath = resolve(root, 'syntaxes/asmetal.generated.json');

// ---------------------------------------------------------------------------
// Manual part: how each category of the .jj maps to a TextMate scope. It only
// changes when the grammar gets a new section or identifier kind (the script reports it).
// ---------------------------------------------------------------------------

// .jj section -> scope of the keywords declared in it.
const SECTION_SCOPES = {
  'asm structure': 'keyword.other.structure',
  'functions': 'storage.modifier',
  'domains': 'storage.type',
  'structured type domain': 'support.type',
  'constant term': 'constant.language',
  'extended term': 'keyword.control',
  'rules': 'keyword.control',
};

// Keywords whose .jj section does not match their visual role.
const OVERRIDES = {
  function: 'storage.type', rule: 'storage.type', macro: 'storage.type',
  turbo: 'storage.type', main: 'keyword.other.structure',
};

// Word tokens that are not keywords ("i" is the imaginary part of complex numbers).
const IGNORED = new Set(['i']);

// Tokens colored by the hand-written grammar (asmetal.tmLanguage.json), not by this script.
const HAND_WRITTEN = new Set(['NUMBER', 'NATNUMBER', 'REAL_NUMBER', 'COMPLEX_NUMBER', 'CHAR_LITERAL', 'STRING_LITERAL']);

// Section holding the symbolic operators.
const OPERATOR_SECTION = 'infix operators';

// Identifier token -> scope. null = matched but not colored.
const IDENTIFIER_SCOPES = {
  ID_VARIABLE: null,
  ID_ENUM: 'constant.other.enum',
  ID_DOMAIN: 'entity.name.type.domain',
  ID_RULE: 'entity.name.function.rule',
  ID_AXIOM: 'entity.name.function.invariant',
  ID_CTL: 'entity.name.function.property',
  ID_LTL: 'entity.name.function.property',
  ID_FUNCTION: null,
};

// Identifier token -> scope when it is followed by "(", i.e. a function call.
const CALL_SCOPES = {
  ID_FUNCTION: 'entity.name.function.call',
};

// Lexical state entered after a keyword -> scope of the token read in that state.
const STATE_SCOPES = {
  GENERIC_ID: 'entity.name.namespace',   // asm NAME, module NAME, init NAME
  MODULE_ID: 'string.unquoted.path',     // import PATH
};

// ":=" (the update rule) is written inline in the grammar, not in the operator section.
// It changes the state rather than computing a value: an assignment, not an expression operator.
const ASSIGNMENT = ':=';

// ---------------------------------------------------------------------------
// Reading the .jj: the token declarations of its TOKEN blocks.
// ---------------------------------------------------------------------------

const text = readFileSync(jjPath, 'utf8').replace(/\r\n?/g, '\n');
const lineOf = (pos) => text.slice(0, pos).split('\n').length;

// Index right after the "..." string of s that starts at i (the opening quote).
function skipString(s, i) {
  for (i++; i < s.length && s[i] !== '"'; i++) if (s[i] === '\\') i++;
  return i + 1;
}

// Index right after the comment starting at i, and the section it names if it is a
// section header: "//for rules" or "/* INFIX OPERATORS */".
function readComment(i) {
  const isLine = text.startsWith('//', i);
  const end = isLine ? text.indexOf('\n', i) : text.indexOf('*/', i) + 2;
  const inner = text.slice(i + 2, isLine ? end : end - 2);
  const header = isLine ? inner.match(/^\s*for\s+(.+?)\s*$/i) : inner.match(/^\s*([A-Z][A-Z ]+?)\s*$/);
  return { end, section: header ? header[1].toLowerCase() : null };
}

// Index of the '>' closing a declaration body that starts at i. The body may contain
// nested references (< LETTER >), strings and line comments.
function findDeclarationEnd(i) {
  let level = 0;
  while (i < text.length) {
    if (text[i] === '"') { i = skipString(text, i); continue; }
    if (text.startsWith('//', i)) { i = text.indexOf('\n', i); continue; }
    if (text[i] === '<') level++;
    if (text[i] === '>') { if (level === 0) return i; level--; }
    i++;
  }
  return i;
}

// The declaration "< NAME : body > [: NEXT_STATE]" starting at i, or null if there is none.
function readDeclaration(i, lexState, section) {
  const head = text.slice(i).match(/^<\s*(#?)(\w+)\s*:/);
  if (!head) return null;
  const bodyStart = i + head[0].length;
  const close = findDeclarationEnd(bodyStart);
  const next = text.slice(close + 1).match(/^\s*:\s*(\w+)/);
  return {
    decl: {
      name: head[2], private: head[1] === '#', section, lexState,
      nextState: next && next[1] !== 'DEFAULT' ? next[1] : null,
      body: text.slice(bodyStart, close), line: lineOf(i),
    },
    end: close + 1 + (next ? next[0].length : 0),
  };
}

// Reads one TOKEN block, from just after its '{' to the matching '}'.
function readBlock(i, lexState) {
  const decls = [];
  let section = null;   // each block starts with no section: its own headers set it
  let depth = 1;
  while (i < text.length && depth > 0) {
    if (text[i] === '"') { i = skipString(text, i); continue; }
    if (text.startsWith('//', i) || text.startsWith('/*', i)) {
      const comment = readComment(i);
      if (comment.section) section = comment.section;
      i = comment.end; continue;
    }
    if (text[i] === '<' && depth === 1) {
      const d = readDeclaration(i, lexState, section);
      if (d) { decls.push(d.decl); i = d.end; continue; }
    }
    if (text[i] === '{') depth++;
    if (text[i] === '}') depth--;
    i++;
  }
  return { decls, end: i };
}

// All the token declarations of the .jj, with their section and lexical state.
function readTokenDeclarations() {
  const decls = [];
  const blockStart = /(?:<\s*(\w+)\s*>\s*)?\bTOKEN\s*(?:\[[^\]]*\])?\s*:\s*\{/g;
  let m;
  while ((m = blockStart.exec(text))) {
    const block = readBlock(m.index + m[0].length, m[1] ?? 'DEFAULT');
    decls.push(...block.decls);
    blockStart.lastIndex = block.end;
  }
  return decls;
}

// ---------------------------------------------------------------------------
// Translating a JavaCC regular expression into a TextMate (Oniguruma) regex.
// A small recursive-descent parser: alt -> seq -> atom -> charClass.
// ---------------------------------------------------------------------------

const escape = (s) => s.replace(/[\\^$.*+?()[\]{}|\-\/]/g, '\\$&');

function translate(body, privateDefs) {
  let p = 0;
  const src = body.replace(/\/\/[^\n]*/g, '');
  const ws = () => { while (/\s/.test(src[p] ?? '')) p++; };   // skips whitespace
  const readStr = () => {
    const start = p; p = skipString(src, p);
    return JSON.parse(src.slice(start, p));   // handles \n, \\ etc. as Java does
  };

  function charClass() {
    let neg = false;
    if (src[p] === '~') { neg = true; p++; ws(); }
    p++; // '['
    const items = [];
    for (;;) {
      ws();
      if (src[p] === ']') { p++; break; }
      if (src[p] === ',') { p++; continue; }
      const a = readStr(); ws();
      if (src[p] === '-') { p++; ws(); const b = readStr(); items.push(`${escape(a)}-${escape(b)}`); }
      else items.push(escape(a).replace(/\n/, '\\n').replace(/\r/, '\\r'));
    }
    if (!items.length) return neg ? '[\\s\\S]' : '(?!)';   // ~[ ] = any character
    return `[${neg ? '^' : ''}${items.join('')}]`;
  }

  function atom() {
    ws();
    const c = src[p];
    if (c === '"') return escape(readStr());
    if (c === '[' || c === '~') return charClass();
    if (c === '(') { p++; const e = alt(); ws(); p++; return `(?:${e})`; }
    if (c === '<') {
      const ref = src.slice(p).match(/^<\s*(\w+)\s*>/);
      p += ref[0].length;
      if (!(ref[1] in privateDefs)) throw new Error(`unknown reference <${ref[1]}>`);
      return `(?:${privateDefs[ref[1]]})`;
    }
    throw new Error(`cannot translate "${src.slice(p, p + 20)}"`);
  }

  function seq() {
    const parts = [];
    for (;;) {
      ws();
      if (p >= src.length || src[p] === '|' || src[p] === ')') break;
      let a = atom(); ws();
      if (p < src.length && '*+?'.includes(src[p])) a += src[p++];
      parts.push(a);
    }
    return parts.join('');
  }

  function alt() {
    const parts = [seq()];
    while ((ws(), src[p] === '|')) { p++; parts.push(seq()); }
    return parts.length > 1 ? parts.join('|') : parts[0];
  }

  return alt();
}

// ---------------------------------------------------------------------------
// Sorting the declarations. Problems are collected in errors, reported together.
// ---------------------------------------------------------------------------

// Private tokens (<#LETTER>...): regex fragments that other tokens refer to.
function translatePrivate(decls, errors) {
  const privateDefs = {};
  for (const d of decls.filter(d => d.private)) {
    try { privateDefs[d.name] = translate(d.body, privateDefs); }
    catch (e) { errors.push(`line ${d.line}: <#${d.name}>: ${e.message}`); }
  }
  return privateDefs;
}

const wordOnly = /^\s*"[A-Za-z_]+"(?:\s*\|\s*"[A-Za-z_]+")*\s*$/;
const symbolOnly = /^\s*"[^A-Za-z0-9_"\s]+"\s*$/;

// The public tokens of the default lexical state: keywords, symbolic operators and identifiers.
function classify(decls, privateDefs, errors) {
  const tokens = {
    keywords: new Map(),      // scope -> Set(words)
    keywordScope: new Map(),  // word -> scope
    allWords: new Set(),      // every word token, keywords and ignored ones
    symbols: new Set(),
    identifiers: [],          // { name, scope, regex } in declaration order
    stateSwitches: [],        // { word, state }: keywords that switch the lexical state
  };
  for (const d of decls.filter(d => !d.private && d.lexState === 'DEFAULT')) {
    if (wordOnly.test(d.body)) addKeywords(d, tokens, errors);
    else if (d.section === OPERATOR_SECTION && symbolOnly.test(d.body)) tokens.symbols.add(JSON.parse(d.body.trim()));
    else if (d.name.startsWith('ID_')) addIdentifier(d, tokens, privateDefs, errors);
    else if (!HAND_WRITTEN.has(d.name)) {
      errors.push(`line ${d.line}: token ${d.name} is not a keyword, an operator or an identifier, and the hand-written grammar does not cover it`);
    }
  }
  return tokens;
}

// The words of a declaration such as < X : "a" | "b" >, each with the scope of its section.
function addKeywords(d, tokens, errors) {
  for (const [, word] of d.body.matchAll(/"([A-Za-z_]+)"/g)) {
    tokens.allWords.add(word);
    if (IGNORED.has(word)) continue;
    const scope = OVERRIDES[word] ?? SECTION_SCOPES[d.section];
    if (!scope) { errors.push(`line ${d.line}: keyword "${word}" in section "${d.section}" has no scope`); continue; }
    if (!tokens.keywords.has(scope)) tokens.keywords.set(scope, new Set());
    tokens.keywords.get(scope).add(word);
    tokens.keywordScope.set(word, scope);
    if (d.nextState) tokens.stateSwitches.push({ word, state: d.nextState });
  }
}

// An ID_* token: its scope from IDENTIFIER_SCOPES and its body translated into a regex.
function addIdentifier(d, tokens, privateDefs, errors) {
  if (!(d.name in IDENTIFIER_SCOPES)) { errors.push(`line ${d.line}: identifier ${d.name} has no scope`); return; }
  try { tokens.identifiers.push({ name: d.name, scope: IDENTIFIER_SCOPES[d.name], regex: translate(d.body, privateDefs) }); }
  catch (e) { errors.push(`line ${d.line}: ${d.name}: ${e.message}`); }
}

// The tokens of each non-default lexical state, as one alternation per state.
function stateRegexes(decls, privateDefs, errors) {
  const stateRegex = {};
  for (const d of decls.filter(d => !d.private && d.lexState !== 'DEFAULT')) {
    try {
      const r = translate(d.body, privateDefs);
      stateRegex[d.lexState] = stateRegex[d.lexState] ? `${stateRegex[d.lexState]}|${r}` : r;
    } catch (e) { errors.push(`line ${d.line}: ${d.name}: ${e.message}`); }
  }
  return stateRegex;
}

// Named operators (and, or...): lexed as ID_FUNCTION, recognized by LOOKAHEADs in the
// expression rules (outside comments).
function findNamedOperators(allWords) {
  const namedOperator = /getToken\(1\)\.kind\s*==\s*ID_FUNCTION\s*&&\s*getToken\(1\)\.image\.equals\("([A-Za-z_]+)"\)/;
  const operatorWords = new Set();
  for (const line of text.split('\n')) {
    const m = line.replace(/\/\/.*$/, '').match(namedOperator);
    if (m && !allWords.has(m[1])) operatorWords.add(m[1]);
  }
  return operatorWords;
}

// What the .jj should contain but did not: a sign that it changed in a way the script does not know.
function checkCompleteness(decls, tokens, stateRegex, operatorWords, errors) {
  // A removed or renamed section header would silently move its keywords to the previous section.
  const seen = new Set(decls.map(d => d.section));
  for (const section of Object.keys(SECTION_SCOPES)) {
    if (!seen.has(section)) errors.push(`section header "${section}" not found in the .jj: was it renamed or removed?`);
  }
  for (const { word, state } of tokens.stateSwitches) {
    if (!(state in STATE_SCOPES)) errors.push(`keyword "${word}" switches to state ${state}, which has no scope`);
    else if (!stateRegex[state]) errors.push(`state ${state} (after "${word}") has no tokens`);
  }
  if (!tokens.stateSwitches.length) errors.push('no keyword switches the lexical state: did the .jj change?');
  for (const name of Object.keys(IDENTIFIER_SCOPES)) {
    if (!tokens.identifiers.some(i => i.name === name)) errors.push(`identifier ${name} no longer exists in the .jj`);
  }
  if (!operatorWords.size) errors.push('no named operators found: did the LOOKAHEAD pattern change?');
  if (!tokens.symbols.size) errors.push(`section "${OPERATOR_SECTION}" not found or empty`);
  if (!text.includes(`"${ASSIGNMENT}"`)) errors.push(`"${ASSIGNMENT}" not found in the .jj`);
}

// ---------------------------------------------------------------------------
// Building the grammar. Order matters: TextMate applies the first rule that matches.
// ---------------------------------------------------------------------------

// Word boundary that also works before "$".
const start = '(?<![A-Za-z0-9_$])';
const end = '(?![A-Za-z0-9_])';

function buildPatterns(tokens, stateRegex, operatorWords) {
  return [
    ...stateSwitchPatterns(tokens, stateRegex),   // "asm Name" first: Name is not an enum constant
    ...keywordPatterns(tokens),
    ...operatorPatterns(tokens, operatorWords),   // ":=" before "=", longest symbols first
    ...identifierPatterns(tokens),                // .jj order, a call before its plain rule
  ];
}

// Keyword + the token read in the state it switches to, so that "asm ATM3" is read as
// one unit and ATM3 is not taken for an enum constant. One rule per (state, scope) pair.
function stateSwitchPatterns(tokens, stateRegex) {
  // A Map cannot use a pair as a key, so the pair is joined into one string: "state|scope".
  const groups = new Map();  // "state|scope" -> words
  for (const { word, state } of tokens.stateSwitches) {
    const key = `${state}|${tokens.keywordScope.get(word)}`;
    if (!groups.has(key)) groups.set(key, []);
    groups.get(key).push(word);
  }
  const patterns = [];
  for (const [key, words] of groups) {
    const [state, scope] = key.split('|');
    patterns.push({
      match: `${start}(${words.sort().join('|')})${end}\\s+(${stateRegex[state]})`,
      captures: { 1: { name: `${scope}.asmetal` }, 2: { name: `${STATE_SCOPES[state]}.asmetal` } },
    });
  }
  return patterns;
}

// One rule per keyword scope.
function keywordPatterns(tokens) {
  const patterns = [];
  for (const [scope, words] of tokens.keywords) {
    patterns.push({ name: `${scope}.asmetal`, match: `${start}(?:${[...words].sort().join('|')})${end}` });
  }
  return patterns;
}

// Named operators, then ":=" before the other operators, so "=" does not take the second
// half of ":=". Symbols longest first, so "<=" is not read as "<" followed by "=".
function operatorPatterns(tokens, operatorWords) {
  const sortedSymbols = [...tokens.symbols].sort((a, b) => b.length - a.length).map(escape);
  return [
    { name: 'keyword.operator.expression.asmetal', match: `${start}(?:${[...operatorWords].sort().join('|')})${end}` },
    { name: 'keyword.operator.assignment.asmetal', match: escape(ASSIGNMENT) },
    { name: 'keyword.operator.asmetal', match: `(?:${sortedSymbols.join('|')})` },
  ];
}

// Identifiers in .jj declaration order: on a length tie JavaCC picks the one declared
// first; "end" forces a whole word (the lexer takes the longest match). A call rule
// (name followed by "(") comes right before the plain rule of the same token.
function identifierPatterns(tokens) {
  const patterns = [];
  for (const id of tokens.identifiers) {
    if (CALL_SCOPES[id.name]) {
      patterns.push({ name: `${CALL_SCOPES[id.name]}.asmetal`, match: `${start}(?:${id.regex})${end}(?=\\s*\\()` });
    }
    if (id.scope) patterns.push({ name: `${id.scope}.asmetal`, match: `${start}(?:${id.regex})${end}` });
    else patterns.push({ match: `${start}(?:${id.regex})${end}` });   // consumed, not colored
  }
  return patterns;
}

// ---------------------------------------------------------------------------
// Main
// ---------------------------------------------------------------------------

const errors = [];
const decls = readTokenDeclarations();
const privateDefs = translatePrivate(decls, errors);
const tokens = classify(decls, privateDefs, errors);
const stateRegex = stateRegexes(decls, privateDefs, errors);
const operatorWords = findNamedOperators(tokens.allWords);
checkCompleteness(decls, tokens, stateRegex, operatorWords, errors);
if (errors.length) {
  console.error(errors.join('\n'));
  process.exit(1);
}

const grammar = {
  $comment: 'GENERATED by scripts/generate-grammar.mjs from ASMParser.jj. Do not edit by hand.',
  scopeName: 'source.asmetal.generated',
  patterns: buildPatterns(tokens, stateRegex, operatorWords),
};
writeFileSync(outPath, JSON.stringify(grammar, null, 2) + '\n');

const nKeywords = [...tokens.keywords.values()].reduce((n, s) => n + s.size, 0);
console.log(`${nKeywords} keywords, ${operatorWords.size} named operators, ` +
  `${tokens.symbols.size} symbolic operators, ${tokens.identifiers.length} identifier kinds, ` +
  `${tokens.stateSwitches.length} state-switching keywords -> ${outPath}`);
