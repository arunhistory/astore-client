import { describe, expect, it } from 'vitest';
import { faqs, legal, notices } from './content';

describe('公開側の確認用データ', () => {
  it('お知らせ8件は全種類を含み、日付が異なる', () => {
    expect(notices).toHaveLength(8);
    expect(new Set(notices.map((n) => n.kind)).size).toBe(6);
    expect(new Set(notices.map((n) => n.published_at)).size).toBe(8);
  });

  it('FAQは共通6件、アプリ別6件', () => {
    expect(faqs.filter((f) => f.app_slug === null)).toHaveLength(6);
    expect(faqs.filter((f) => f.app_slug !== null)).toHaveLength(6);
    expect(new Set(faqs.map((f) => f.slug)).size).toBe(12);
  });

  it('規約5種に模擬表示と3〜5段落を含む', () => {
    expect(legal).toHaveLength(5);
    expect(new Set(legal.map((d) => d.kind)).size).toBe(5);
    expect(legal.filter((d) => d.requires_consent)).toHaveLength(2);
    for (const doc of legal) {
      expect(doc.body_md).toContain('（模擬）');
      const sections = doc.body_md.match(/^## /gm) ?? [];
      expect(sections.length).toBeGreaterThanOrEqual(3);
      expect(sections.length).toBeLessThanOrEqual(5);
    }
  });
});
