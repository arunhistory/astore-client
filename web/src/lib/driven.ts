import { writable } from 'svelte/store';
import type { AppSummary, Notice } from './types';

export interface Section {
  id: string;
  kind: string;
  title: string;
  caption?: string;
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
const kinds = new Set(['banner', 'featured', 'ranking', 'new', 'genre', 'apps', 'notice']);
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
