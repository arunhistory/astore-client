#!/usr/bin/env node
// 20 §13 の言葉の検査：新しいコードに辞書以外の日本語の文字列が無いこと。
// 対象：launcher/・shared/ は全部。android/・web/ は docs/i18n-baseline.txt に無いファイル。
// 例外：試験のコード・ログ・コメント。一覧（baseline）は増やしてはいけない（増えたら失敗）。
// 使い方：node tools/i18n-check.mjs [--write-baseline]
import { readFileSync, readdirSync, statSync, writeFileSync, existsSync } from 'node:fs';
import { join, relative } from 'node:path';

const root = new URL('..', import.meta.url).pathname;
const jp = /[\p{Script=Hiragana}\p{Script=Katakana}\p{Script=Han}]/u;
const roots = [
  ['android/src/main', /\.kt$/],
  ['shared/src/main', /\.kt$/],
  ['launcher/src/main', /\.kt$/],
  ['admin-android/src/main', /\.kt$/],
  ['web/src', /\.(svelte|ts)$/],
];
const skip = (p) => /(^|\/)(test|androidTest|mocks|e2e)\//.test(p) || /\.test\.ts$|\.d\.ts$/.test(p);

function walk(dir, out = []) {
  if (!existsSync(dir)) return out;
  for (const name of readdirSync(dir)) {
    const p = join(dir, name);
    if (statSync(p).isDirectory()) walk(p, out);
    else out.push(p);
  }
  return out;
}

// コメントを除いたコードの中の文字列リテラル（"…"・'…'・`…`）を取り出す。
function literals(code, kotlin) {
  const found = [];
  let i = 0;
  while (i < code.length) {
    const c = code[i];
    const n = code[i + 1];
    if (c === '/' && n === '/') {
      i = code.indexOf('\n', i);
      if (i < 0) break;
      continue;
    }
    if (c === '/' && n === '*') {
      const e = code.indexOf('*/', i + 2);
      i = e < 0 ? code.length : e + 2;
      continue;
    }
    if (c === '"' || c === "'" || c === '`') {
      const triple = kotlin && code.startsWith('"""', i);
      const end = triple ? '"""' : c;
      let j = i + end.length;
      while (j < code.length && !code.startsWith(end, j)) j += code[j] === '\\' && !triple ? 2 : 1;
      const line = code.slice(code.lastIndexOf('\n', i) + 1, code.indexOf('\n', i));
      found.push({ text: code.slice(i, j + end.length), line });
      i = j + end.length;
      continue;
    }
    i++;
  }
  return found;
}

const logLine = /\b(Log\.[dewiv]|println|console\.(log|warn|error)|logger\.)/;

export function violations(path, source) {
  const kotlin = path.endsWith('.kt');
  const bad = [];
  if (path.endsWith('.svelte')) {
    // テンプレート（<script>・<style> の外）の文字。コメント <!-- --> は除く。
    const template = source
      .replace(/<script[\s\S]*?<\/script>/g, '')
      .replace(/<style[\s\S]*?<\/style>/g, '')
      .replace(/<!--[\s\S]*?-->/g, '');
    if (jp.test(template)) bad.push('template');
    for (const m of source.matchAll(/<script[^>]*>([\s\S]*?)<\/script>/g))
      for (const l of literals(m[1], false)) if (jp.test(l.text) && !logLine.test(l.line)) bad.push(l.text);
    return bad;
  }
  for (const l of literals(source, kotlin)) if (jp.test(l.text) && !logLine.test(l.line)) bad.push(l.text);
  return bad;
}

const files = roots.flatMap(([dir, ext]) =>
  walk(join(root, dir))
    .map((p) => relative(root, p))
    .filter((p) => ext.test(p) && !skip(p)),
);
const baselinePath = join(root, 'docs/i18n-baseline.txt');
const flagged = files.filter((p) => violations(p, readFileSync(join(root, p), 'utf8')).length);

if (process.argv.includes('--write-baseline')) {
  const keep = flagged.filter((p) => p.startsWith('android/') || p.startsWith('web/') || p.startsWith('admin-android/'));
  writeFileSync(baselinePath, keep.sort().join('\n') + '\n');
  console.log('baseline', keep.length);
  process.exit(0);
}
const baseline = new Set(readFileSync(baselinePath, 'utf8').split('\n').filter(Boolean));
const errors = flagged.filter((p) => !baseline.has(p));
for (const p of errors) {
  console.error(p);
  for (const v of violations(p, readFileSync(join(root, p), 'utf8')).slice(0, 5)) console.error('  ' + v);
}
if (errors.length) {
  console.error(`辞書以外の日本語があります：${errors.length} ファイル`);
  process.exit(1);
}
console.log(`言葉の検査：OK（一覧 ${baseline.size} 件）`);
