import { describe, expect, it } from 'vitest';
import {
  announcement,
  defaults,
  maintenance,
  moreHref,
  visibleSections,
  type Home,
} from './driven';

describe('WP4G', () => {
  const section = (id: string, kind: string) => ({ id, kind, title: id, items: [] });
  it('WP4G-V01 区画順を保持', () => {
    const home: Home = { version: 'v', sections: [section('b', 'new'), section('a', 'apps')] };
    expect(visibleSections(home).map((s) => s.id)).toEqual(['b', 'a']);
    expect(moreHref({ list: 'featured' })).toBe('/apps?list=featured');
    expect(moreHref({ list: 'apps', sort: 'popular', genre: 'game' })).toBe(
      '/apps?list=apps&sort=popular&genre=game',
    );
    expect(moreHref({ list: 'apps', sort: 'new' })).toBe('/apps?list=apps&sort=new');
    expect(moreHref(null)).toBeNull();
  });
  it('WP4G-V02 未知区画を除外', () => {
    const home: Home = {
      version: 'v',
      sections: [section('a', 'banner'), section('b', 'video'), section('c', 'notice')],
    };
    expect(visibleSections(home).map((s) => s.id)).toEqual(['a', 'c']);
  });
  it('WP4G-V03 お知らせ帯', () => {
    const item = { text: '告知', url: '/notices', level: 'info' as const };
    expect(announcement({ ...defaults, announcement: item }, 'https://example.test')).toEqual(item);
    expect(
      announcement(
        { ...defaults, announcement: { ...item, url: 'https://other.test/' } },
        'https://example.test',
      ),
    ).toBeNull();
  });
  it('WP4G-V04 メンテナンス帯', () => {
    expect(maintenance(defaults)).toBeNull();
    expect(maintenance({ ...defaults, maintenance: { enabled: true, message: '作業中' } })).toBe(
      '作業中',
    );
  });
});
