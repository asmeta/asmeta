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

// Reads the token declarations from the TOKEN blocks of the .jj.

const text = readFileSync(jjPath, 'utf8').replace(/\r\n?/g, '\n');
const lineOf = (pos) => text.slice(0, pos).split('\n').length;

// Skips a "..." string starting at i (the opening quote); returns the index after it.
function skipString(i) {
  for (i++; i < text.length && text[i] !== '"'; i++) if (text[i] === '\\') i++;
  return i + 1;
}

// Walks every `[<STATE>] TOKEN : { ... }` block and returns its `< NAME : body > [: NEXT_STATE]`
// declarations with their section (the last section comment seen before them).
function readTokenDeclarations() {
  const decls = [];
  let section = null;
  const blockStart = /(?:<\s*(\w+)\s*>\s*)?\bTOKEN\s*(?:\[[^\]]*\])?\s*:\s*\{/g;
  let m;
  while ((m = blockStart.exec(text))) {
    const lexState = m[1] ?? 'DEFAULT';
    let i = m.index + m[0].length;
    let depth = 1;
    while (i < text.length && depth > 0) {
      const c = text[i];
      if (c === '"') { i = skipString(i); continue; }
      if (text.startsWith('//', i)) {
        const end = text.indexOf('\n', i);
        const s = text.slice(i + 2, end).match(/^\s*for\s+(.+?)\s*$/i);
        if (s) section = s[1].toLowerCase();
        i = end; continue;
      }
      if (text.startsWith('/*', i)) {
        const end = text.indexOf('*/', i);
        const s = text.slice(i + 2, end).match(/^\s*([A-Z][A-Z ]+?)\s*$/);
        if (s) section = s[1].toLowerCase();
        i = end + 2; continue;
      }
      if (c === '{') depth++;
      if (c === '}') depth--;
      if (c === '<' && depth === 1) {
        const head = text.slice(i).match(/^<\s*(#?)(\w+)\s*:/);
        if (head) {
          // Body up to the '>' closing the declaration (it may contain < LETTER >).
          let j = i + head[0].length;
          let level = 0;
          const bodyStart = j;
          while (j < text.length) {
            if (text[j] === '"') { j = skipString(j); continue; }
            if (text.startsWith('//', j)) { j = text.indexOf('\n', j); continue; }
            if (text[j] === '<') level++;
            if (text[j] === '>') { if (level === 0) break; level--; }
            j++;
          }
          const next = text.slice(j + 1).match(/^\s*:\s*(\w+)/);
          decls.push({
            name: head[2], private: head[1] === '#', section, lexState,
            nextState: next && next[1] !== 'DEFAULT' ? next[1] : null,
            body: text.slice(bodyStart, j), line: lineOf(i),
          });
          i = j + 1 + (next ? next[0].length : 0); continue;
        }
      }
      i++;
    }
    blockStart.lastIndex = i;
  }
  return decls;
}

// Translates a JavaCC regular expression into a TextMate (Oniguruma) regex.

function translate(body, privateDefs) {
  let p = 0;
  const src = body.replace(/\/\/[^\n]*/g, '');
  const ws = () => { while (/\s/.test(src[p] ?? '')) p++; };
  const esc = (s) => s.replace(/[\\^$.*+?()[\]{}|\-\/]/g, '\\$&');
  const readStr = () => {
    const start = p; p = skipIn(p);
    return JSON.parse(src.slice(start, p));   // handles \n, \\ etc. as Java does
  };
  const skipIn = (i) => { for (i++; src[i] !== '"'; i++) if (src[i] === '\\') i++; return i + 1; };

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
      if (src[p] === '-') { p++; ws(); const b = readStr(); items.push(`${esc(a)}-${esc(b)}`); }
      else items.push(esc(a).replace(/\n/, '\\n').replace(/\r/, '\\r'));
    }
    if (!items.length) return neg ? '[\\s\\S]' : '(?!)';   // ~[ ] = any character
    return `[${neg ? '^' : ''}${items.join('')}]`;
  }

  function atom() {
    ws();
    const c = src[p];
    if (c === '"') return esc(readStr());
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

// Sorts the declarations into keywords, operators, identifiers and lexical states.

const decls = readTokenDeclarations();
const errors = [];
const keywords = new Map();      // scope -> Set(words)
const allWords = new Set();
const symbols = new Set();
const identifiers = [];          // { scope, regex } in declaration order

const wordOnly = /^\s*"[A-Za-z_]+"(?:\s*\|\s*"[A-Za-z_]+")*\s*$/;
const symbolOnly = /^\s*"[^A-Za-z0-9_"\s]+"\s*$/;

const privateDefs = {};
for (const d of decls.filter(d => d.private)) {
  try { privateDefs[d.name] = translate(d.body, privateDefs); }
  catch (e) { errors.push(`line ${d.line}: <#${d.name}>: ${e.message}`); }
}

const keywordScope = new Map();  // word -> scope
const stateSwitches = [];        // { word, state }
for (const d of decls.filter(d => !d.private && d.lexState === 'DEFAULT')) {
  if (wordOnly.test(d.body)) {
    for (const [, word] of d.body.matchAll(/"([A-Za-z_]+)"/g)) {
      allWords.add(word);
      if (IGNORED.has(word)) continue;
      const scope = OVERRIDES[word] ?? SECTION_SCOPES[d.section];
      if (!scope) { errors.push(`line ${d.line}: keyword "${word}" in section "${d.section}" has no scope`); continue; }
      if (!keywords.has(scope)) keywords.set(scope, new Set());
      keywords.get(scope).add(word);
      keywordScope.set(word, scope);
      if (d.nextState) stateSwitches.push({ word, state: d.nextState });
    }
  } else if (d.section === OPERATOR_SECTION && symbolOnly.test(d.body)) {
    symbols.add(JSON.parse(d.body.trim()));
  } else if (d.name.startsWith('ID_')) {
    if (!(d.name in IDENTIFIER_SCOPES)) { errors.push(`line ${d.line}: identifier ${d.name} has no scope`); continue; }
    try { identifiers.push({ name: d.name, scope: IDENTIFIER_SCOPES[d.name], regex: translate(d.body, privateDefs) }); }
    catch (e) { errors.push(`line ${d.line}: ${d.name}: ${e.message}`); }
  }
}

// Tokens of each non-default lexical state, as one alternation per state.
const stateRegex = {};
for (const d of decls.filter(d => !d.private && d.lexState !== 'DEFAULT')) {
  try {
    const r = translate(d.body, privateDefs);
    stateRegex[d.lexState] = stateRegex[d.lexState] ? `${stateRegex[d.lexState]}|${r}` : r;
  } catch (e) { errors.push(`line ${d.line}: ${d.name}: ${e.message}`); }
}
for (const { word, state } of stateSwitches) {
  if (!(state in STATE_SCOPES)) errors.push(`keyword "${word}" switches to state ${state}, which has no scope`);
  else if (!stateRegex[state]) errors.push(`state ${state} (after "${word}") has no tokens`);
}
if (!stateSwitches.length) errors.push('no keyword switches the lexical state: did the .jj change?');

// Named operators, in the expression rules (outside comments).
const namedOperator = /getToken\(1\)\.kind\s*==\s*ID_FUNCTION\s*&&\s*getToken\(1\)\.image\.equals\("([A-Za-z_]+)"\)/;
const operatorWords = new Set();
for (const line of text.split('\n')) {
  const m = line.replace(/\/\/.*$/, '').match(namedOperator);
  if (m && !allWords.has(m[1])) operatorWords.add(m[1]);
}

for (const name of Object.keys(IDENTIFIER_SCOPES)) {
  if (!identifiers.some(i => i.name === name)) errors.push(`identifier ${name} no longer exists in the .jj`);
}
if (!operatorWords.size) errors.push('no named operators found: did the LOOKAHEAD pattern change?');
if (!symbols.size) errors.push(`section "${OPERATOR_SECTION}" not found or empty`);

// ":=" (the update rule) is written inline in the grammar, not in the operator section.
// It changes the state rather than computing a value: an assignment, not an expression operator.
const ASSIGNMENT = ':=';
if (!text.includes(`"${ASSIGNMENT}"`)) errors.push(`"${ASSIGNMENT}" not found in the .jj`);

if (errors.length) {
  console.error(errors.join('\n'));
  process.exit(1);
}

// Builds the generated grammar. Order matters: TextMate applies the first rule that matches.

const escape = (s) => s.replace(/[\\^$.*+?()[\]{}|\-\/]/g, '\\$&');
// Word boundary that also works before "$".
const start = '(?<![A-Za-z0-9_$])';
const end = '(?![A-Za-z0-9_])';

const patterns = [];
// Keyword + the token read in the state it switches to. These come first, so that
// "asm ATM3" is read as one unit and ATM3 is not taken for an enum constant.
const switchGroups = new Map();  // "state|scope" -> words
for (const { word, state } of stateSwitches) {
  const key = `${state}|${keywordScope.get(word)}`;
  if (!switchGroups.has(key)) switchGroups.set(key, []);
  switchGroups.get(key).push(word);
}
for (const [key, words] of switchGroups) {
  const [state, scope] = key.split('|');
  patterns.push({
    match: `${start}(${words.sort().join('|')})${end}\\s+(${stateRegex[state]})`,
    captures: { 1: { name: `${scope}.asmetal` }, 2: { name: `${STATE_SCOPES[state]}.asmetal` } },
  });
}
for (const [scope, words] of keywords) {
  patterns.push({ name: `${scope}.asmetal`, match: `${start}(?:${[...words].sort().join('|')})${end}` });
}
patterns.push({ name: 'keyword.operator.expression.asmetal', match: `${start}(?:${[...operatorWords].sort().join('|')})${end}` });
// Longest symbols first, so "<=" is not read as "<" followed by "=".
const sortedSymbols = [...symbols].sort((a, b) => b.length - a.length).map(escape);
// Before the other operators, so "=" does not take the second half of ":=".
patterns.push({ name: 'keyword.operator.assignment.asmetal', match: escape(ASSIGNMENT) });
patterns.push({ name: 'keyword.operator.asmetal', match: `(?:${sortedSymbols.join('|')})` });
// Identifiers in .jj declaration order: on a length tie JavaCC picks the one
// declared first; "end" forces a whole word (the lexer takes the longest match).
// A call rule (name followed by "(") comes right before the plain rule of the same token.
for (const id of identifiers) {
  if (CALL_SCOPES[id.name]) {
    patterns.push({ name: `${CALL_SCOPES[id.name]}.asmetal`, match: `${start}(?:${id.regex})${end}(?=\\s*\\()` });
  }
  if (id.scope) patterns.push({ name: `${id.scope}.asmetal`, match: `${start}(?:${id.regex})${end}` });
  else patterns.push({ match: `${start}(?:${id.regex})${end}` });   // consumed, not colored
}

const grammar = {
  $comment: 'GENERATED by scripts/generate-grammar.mjs from ASMParser.jj. Do not edit by hand.',
  scopeName: 'source.asmetal.generated',
  patterns,
};
writeFileSync(outPath, JSON.stringify(grammar, null, 2) + '\n');

const nKeywords = [...keywords.values()].reduce((n, s) => n + s.size, 0);
console.log(`${nKeywords} keywords, ${operatorWords.size} named operators, ` +
  `${symbols.size} symbolic operators, ${identifiers.length} identifier kinds, ` +
  `${stateSwitches.length} state-switching keywords -> ${outPath}`);
