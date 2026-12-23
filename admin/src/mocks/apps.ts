import { HttpResponse } from 'msw';
import { endpoint, missing, invalid, error } from './http';
import { demoApp, now, audit } from './data';
import { validGenre } from '../lib/genres';
import { devRegistrationValues } from '../lib/labels';
import type { AdminApp, AdminAppInput, Platform } from '../lib/types';

export const appHandlers = [
  endpoint('get', '/apps', (state) => HttpResponse.json({ items: state.apps })),
  endpoint('post', '/apps', async (state, { request }) => {
    const b = (await request.json()) as AdminAppInput;
    if (
      'is_store' in b ||
      ('dev_registration' in b && !devRegistrationValues.some((v) => v === b.dev_registration))
    )
      return invalid();
    if (!b.slug || !b.name || !b.genre || !validGenre(b.genre)) return invalid();
    if (state.apps.some((a) => a.slug === b.slug))
      return error(409, 'slug_taken', 'Slugは使用済みです');
    const row: AdminApp = {
      ...demoApp,
      ...b,
      id: crypto.randomUUID(),
      slug: b.slug,
      name: b.name,
      genre: b.genre,
      status: b.status ?? 'draft',
      icon_url: null,
      media: [],
      signing_certs: [],
      created_at: now(),
      updated_at: now(),
    };
    state.apps.push(row);
    audit(state, 'app_create', row.id);
    return HttpResponse.json(row, { status: 201 });
  }),
  endpoint('get', '/apps/:id', (state, { params }) => {
    const row = state.apps.find((a) => a.id === params.id);
    return row ? HttpResponse.json(row) : missing();
  }),
  endpoint('patch', '/apps/:id', async (state, { params, request }) => {
    const row = state.apps.find((a) => a.id === params.id);
    if (!row) return missing();
    const b = (await request.json()) as AdminAppInput;
    if (
      'is_store' in b ||
      ('dev_registration' in b && !devRegistrationValues.some((v) => v === b.dev_registration))
    )
      return invalid();
    if (b.slug && state.apps.some((a) => a.id !== row.id && a.slug === b.slug))
      return error(409, 'slug_taken', 'Slugは使用済みです');
    if (b.genre !== undefined && !validGenre(b.genre)) return invalid();
    if (
      b.github_repo &&
      b.github_repo !== row.github_repo &&
      !state.github?.repos.some((r) => r.full_name === b.github_repo)
    )
      return invalid();
    const previous = row.dev_registration ?? 'none';
    Object.assign(row, b, { updated_at: now() });
    audit(state, 'app_update', row.id);
    if (row.dev_registration !== undefined && row.dev_registration !== previous) {
      const entry = state.audit.at(-1);
      if (entry) {
        entry.target_type = 'app';
        entry.detail = {
          previous_dev_registration: previous,
          dev_registration: row.dev_registration,
        };
      }
    }
    return HttpResponse.json(row);
  }),
  endpoint('post', '/apps/:id/icon', async (state, { params, request }) => {
    const row = state.apps.find((a) => a.id === params.id);
    if (!row) return missing();
    const file = (await request.formData()).get('file');
    if (
      !(file instanceof File) ||
      file.size > 5 * 1024 * 1024 ||
      !['image/png', 'image/jpeg', 'image/webp'].includes(file.type)
    ) {
      return error(400, 'invalid_image', '画像を確認してください');
    }
    row.icon_url = '/admin/mock-image.svg';
    return HttpResponse.json(row);
  }),
  endpoint('post', '/apps/:id/media', async (state, { params, request }) => {
    const row = state.apps.find((a) => a.id === params.id);
    if (!row) return missing();
    if (request.headers.get('Content-Type')?.includes('multipart/form-data')) {
      const data = await request.formData();
      const file = data.get('file');
      const platform = data.get('platform');
      if (
        !(file instanceof File) ||
        file.size > 5 * 1024 * 1024 ||
        !['image/png', 'image/jpeg', 'image/webp'].includes(file.type)
      ) {
        return error(400, 'invalid_image', '画像を確認してください');
      }
      if (platform !== null && platform !== 'android' && platform !== 'windows') return invalid();
      row.media.push({
        id: crypto.randomUUID(),
        kind: 'screenshot',
        url: '/admin/mock-image.svg',
        platform,
        sort_order: row.media.length,
      });
    } else {
      const b = (await request.json()) as { kind: string; url: string };
      if (
        b.kind !== 'video' ||
        !/^https:\/\/www\.youtube-nocookie\.com\/embed\/[\w-]+$/.test(b.url)
      )
        return invalid();
      row.media.push({
        id: crypto.randomUUID(),
        kind: 'video',
        url: b.url,
        platform: null,
        sort_order: row.media.length,
      });
    }
    return HttpResponse.json(row, { status: 201 });
  }),
  endpoint('patch', '/apps/:id/media/order', async (state, { params, request }) => {
    const row = state.apps.find((a) => a.id === params.id);
    if (!row) return missing();
    const b = (await request.json()) as { ids: string[] };
    if (
      b.ids.length !== row.media.length ||
      new Set(b.ids).size !== row.media.length ||
      !b.ids.every((id) => row.media.some((m) => m.id === id))
    )
      return invalid();
    row.media = b.ids.map((id, i) => ({ ...row.media.find((m) => m.id === id)!, sort_order: i }));
    return HttpResponse.json(row);
  }),
  endpoint('delete', '/apps/:id/media/:mid', (state, { params }) => {
    const row = state.apps.find((a) => a.id === params.id);
    if (!row || !row.media.some((m) => m.id === params.mid)) return missing();
    row.media = row.media.filter((m) => m.id !== params.mid);
    return HttpResponse.json(row);
  }),
  endpoint('put', '/apps/:id/signing-certs', async (state, { params, request }) => {
    const row = state.apps.find((a) => a.id === params.id);
    if (!row) return missing();
    const b = (await request.json()) as {
      items: { platform: Platform; cert_sha256: string; note?: string }[];
    };
    if (!b.items.every((c) => /^[0-9a-f]{64}$/.test(c.cert_sha256))) return invalid();
    row.signing_certs = b.items.map((c) => ({ ...c, note: c.note ?? null }));
    return HttpResponse.json(row);
  }),
];
