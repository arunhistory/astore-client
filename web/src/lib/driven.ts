import { writable } from 'svelte/store';
import type { AppSummary, Notice } from './types';

export type HomeMore =
  | { list: 'featured' }
  | { list: 'apps'; sort: 'popular' | 'new'; genre?: string };

export function moreHref(more: HomeMore | null | undefined): string | null {
  if (more?.list === 'featured') return '/apps?list=featured';
  if (more?.list !== 'apps' || !['popular', 'new'].includes(more.sort)) return null;
  const query = new URLSearchParams({ list: 'apps', sort: more.sort });
  if (more.genre) query.set('genre', more.genre);
  return '/apps?' + query;
}

export interface Section {
  id: string;
  kind: string;
  title: string;
  caption?: string;
  limit?: number;
  more?: HomeMore | null;
  items: (AppSummary & { image_url?: string })[] | Notice[];
}
export interface Home {
  version: string;
  sections: Section[];
}
export interface DisplayConfig {
  version: string;
  maintenance: { enabled: boolean; message: string };
  announcement: { text: string; url: string; level: 'info' | 'warn' } | null;
  min_store_version_code: number;
  latest_store_version_code: number;
  texts: Record<string, string>;
  windows_launcher?: { published: boolean; store_url: string };
  reviews?: { enabled: boolean };
}
export const defaults: DisplayConfig = {
  version: '',
  maintenance: { enabled: false, message: '' },
  announcement: null,
  min_store_version_code: 0,
  latest_store_version_code: 0,
  texts: {},
};
export const displayConfig = writable(defaults);
const kinds = new Set([
  'banner',
  'featured',
  'ranking',
  'new',
  'genre',
  'apps',
  'notice',
  'age_popular',
]);
export function visibleSections(home: Home) {
  return home.sections.filter((section) => kinds.has(section.kind));
}
export function text(config: DisplayConfig, key: string, fallback: string) {
  return config.texts[key] || fallback;
}
export function announcement(config: DisplayConfig, origin: string) {
  const item = config.announcement;
  if (!item) return null;
  try {
    const url = new URL(item.url, origin);
    return url.origin === origin && !url.username && !url.password ? item : null;
  } catch {
    return null;
  }
}
export function maintenance(config: DisplayConfig) {
  return config.maintenance.enabled ? config.maintenance.message : null;
}
