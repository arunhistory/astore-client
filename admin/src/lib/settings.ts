import type { Faq, Page } from './types';
import { request } from './session';

export type AdminFaq = Faq & { sort_order: number };
export type KnownIssue = {
  id: string;
  app_id: string | null;
  keywords: string[];
  reply: string;
  active: boolean;
};
export type SupportRule = {
  id?: string;
  sort_order: number;
  keywords: string[];
  category: string;
  priority: string;
  faq_slug: string | null;
  auto_reply: boolean;
};
export type GuardRule = {
  kind: string;
  window_sec: number;
  threshold: number;
  action: string;
  action_sec: number;
  enabled: boolean;
};

export function keywords(value: string) {
  return value
    .split('\n')
    .map((word) => word.trim())
    .filter(Boolean);
}

export function move<T>(items: T[], index: number, delta: number) {
  const next = index + delta;
  if (next < 0 || next >= items.length) return items;
  const result = [...items];
  [result[index], result[next]] = [result[next], result[index]];
  return result;
}

export async function fetchAll<T>(path: string) {
  const items: T[] = [];
  const seen = new Set<string>();
  let cursor: string | null = null;
  do {
    const query = new URLSearchParams({ limit: '50' });
    if (cursor) query.set('cursor', cursor);
    const response: Page<T> = await request<Page<T>>(path + '?' + query);
    items.push(...response.items);
    cursor = response.next_cursor;
    if (cursor && seen.has(cursor)) throw Error('ページングが循環しています');
    if (cursor) seen.add(cursor);
  } while (cursor);
  return items;
}
