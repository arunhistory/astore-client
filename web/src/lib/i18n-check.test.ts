import { execFileSync } from 'node:child_process';
import { fileURLToPath } from 'node:url';
import { describe, expect, it } from 'vitest';

// 20 §13：言葉の検査（新しいコードに辞書以外の日本語が無い・一覧を増やさない）。
describe('言葉の検査', () => {
  it('tools/i18n-check.mjs が通る', () => {
    const script = fileURLToPath(new URL('../../../tools/i18n-check.mjs', import.meta.url));
    const out = execFileSync(process.execPath, [script], { encoding: 'utf8' });
    expect(out).toContain('OK');
  });
});
