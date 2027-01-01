export const kinds = [
  'banner',
  'featured',
  'ranking',
  'new',
  'genre',
  'apps',
  'notice',
  'age_popular',
] as const;
export type Kind = (typeof kinds)[number];
export interface Section {
  id: string;
  position: number;
  kind: Kind;
  title: string;
  params: { limit?: number; genre?: string; app_slug?: string; caption?: string; slugs?: string[] };
  platform: 'all' | 'android' | 'pc' | 'windows';
  enabled: boolean;
  starts_at: string | null;
  ends_at: string | null;
}
export interface Config {
  maintenance: { enabled: boolean; message: string };
  announcement: { text: string; url: string; level: 'info' | 'warn' } | null;
  min_store_version_code: number;
  texts: Record<string, string>;
  payments?: Record<string, unknown>;
}
export interface Preview {
  version: string;
  sections: {
    id: string;
    title: string;
    kind: string;
    hidden?: boolean;
    items: { name?: string; title?: string }[];
  }[];
}
export const keys = [
  'home.title',
  'search.placeholder',
  'library.empty',
  'library.update_all',
  'update.required',
  'update.available',
  'login.lead',
  'get_app.headline',
  'get_app.lead',
];
export function initialParams(kind: Kind): Section['params'] {
  switch (kind) {
    case 'banner':
      return { app_slug: '', caption: '' };
    case 'apps':
      return { slugs: [] };
    case 'genre':
      return { genre: '', limit: 5 };
    case 'notice':
      return { limit: 1 };
    case 'age_popular':
      return { limit: 10 };
    default:
      return { limit: 5 };
  }
}
export function payload(sections: Section[]) {
  return { items: sections.map((item, position) => ({ ...item, position })) };
}
export function errors(sections: Section[]): Record<string, string> {
  const out: Record<string, string> = {};
  sections.forEach((s, i) => {
    const prefix = 'items.' + i + '.';
    if (Array.from(s.title).length > 40 || (!s.title && !['banner', 'notice'].includes(s.kind))) {
      out[prefix + 'title'] = '見出しは1〜40文字です';
    }
    if (s.params.limit !== undefined) {
      const min = s.kind === 'notice' ? 1 : 5;
      const max = s.kind === 'notice' ? 3 : 20;
      if (!Number.isInteger(s.params.limit) || s.params.limit < min || s.params.limit > max) {
        out[prefix + 'params.limit'] = min + '〜' + max + '件で指定してください';
      }
    }
    if (s.starts_at && s.ends_at && Date.parse(s.starts_at) >= Date.parse(s.ends_at)) {
      out[prefix + 'ends_at'] = '終了時刻は開始時刻より後にしてください';
    }
    if (
      s.kind === 'banner' &&
      (!s.params.app_slug || Array.from(s.params.caption ?? '').length > 60)
    ) {
      out[prefix + 'params'] = 'アプリと60文字以内の説明を指定してください';
    }
    if (s.kind === 'apps' && (!s.params.slugs?.length || s.params.slugs.length > 20)) {
      out[prefix + 'params'] = '1〜20件のアプリを指定してください';
    }
    if (s.kind === 'genre' && !s.params.genre)
      out[prefix + 'params.genre'] = 'ジャンルを指定してください';
  });
  if (sections.length > 30) out.items = '最大30区画です';
  return out;
}
