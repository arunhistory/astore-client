import { http, HttpResponse } from 'msw';
import {
  apps,
  detail,
  productFor,
  fileFor,
  ownedAt,
  dummyFile,
  dummyText,
  sha256,
  readState,
  save,
  id,
  now,
  token,
} from './data';
import { guard, error } from './http';
import type { LibraryItem } from '../lib/types';

type State = Awaited<ReturnType<typeof readState>>;
function eligible(state: State) {
  if (!state.logged) return error(401, 'unauthenticated', 'ログインしてください');
  if (!state.user.email_verified) return error(403, 'email_unverified', 'メールを確認してください');
  if (state.user.profile_required)
    return error(403, 'profile_required', 'プロフィールを入力してください');
  if (state.user.consent_required.length)
    return error(403, 'consent_required', '規約に再同意してください');
}
export const entitlementHandlers = [
  http.post('/v1/acquire', async ({ request }) => {
    const denied = guard(request);
    if (denied) return denied;
    const state = await readState();
    const blocked = eligible(state);
    if (blocked) return blocked;
    const b = (await request.json()) as { product_id: string };
    const index = apps.findIndex((_, i) => productFor(i) === b.product_id);
    if (index < 0) return error(404, 'not_found', '見つかりません');
    const acquired = ownedAt(state, index) ?? now();
    if (index === 0) {
      state.owned = true;
      state.acquiredAt = acquired;
    } else {
      (state.extraOwned ??= {})[b.product_id] = acquired;
    }
    save(state);
    return HttpResponse.json({
      entitlement_id: id(index === 0 ? 50 : 105 + index * 10),
      product_id: b.product_id,
      acquired_at: acquired,
    });
  }),
  http.get('/v1/library', async ({ request }) => {
    const denied = guard(request);
    if (denied) return denied;
    const state = await readState();
    if (!state.logged) return error(401, 'unauthenticated', 'ログインしてください');
    const items: LibraryItem[] = [];
    for (let index = 0; index < apps.length; index++) {
      const acquired = ownedAt(state, index);
      if (!acquired) continue;
      const app = await detail(true, index);
      items.push({
        app: { slug: app.slug, name: app.name, icon_url: app.icon_url },
        products: app.products.map(({ id, sku, name, platforms }) => ({
          id,
          sku,
          name,
          platforms,
        })),
        builds: app.builds,
        acquired_at: acquired,
      });
    }
    return HttpResponse.json({ items });
  }),
  http.post('/v1/downloads', async ({ request }) => {
    const denied = guard(request);
    if (denied) return denied;
    const state = await readState();
    const blocked = eligible(state);
    if (blocked) return blocked;
    const b = (await request.json()) as { release_file_id: string };
    const index = apps.findIndex((app, i) =>
      app.platforms.some((platform) => fileFor(i, platform) === b.release_file_id),
    );
    if (index < 0) return error(404, 'not_found', '見つかりません');
    if (!ownedAt(state, index)) return error(403, 'no_entitlement', 'このアプリを入手していません');
    const platform = apps[index].platforms.find((p) => fileFor(index, p) === b.release_file_id)!;
    const key = token();
    const expires = Date.now() + 600000;
    state.downloads[key] = { expires, platform };
    save(state);
    return HttpResponse.json({
      url: '/dl/' + key,
      expires_at: new Date(expires).toISOString(),
      sha256: await sha256(dummyText),
      size_bytes: dummyFile.length,
      filename: 'astore-mock.txt',
    });
  }),
  http.get('/dl/:ticket', async ({ request, params }) => {
    const state = await readState();
    const ticket = state.downloads[String(params.ticket)];
    if (!ticket || ticket.expires <= Date.now())
      return error(403, 'no_entitlement', '券が無効です');
    const headers = {
      'Content-Type': 'application/octet-stream',
      'Content-Disposition': 'attachment; filename="astore-mock.txt"',
      'Accept-Ranges': 'bytes',
    };
    const range = request.headers.get('Range');
    if (range) {
      const m = /^bytes=(\d+)-(\d*)$/.exec(range);
      const start = m ? Number(m[1]) : -1;
      const end = m && m[2] ? Math.min(Number(m[2]), dummyFile.length - 1) : dummyFile.length - 1;
      if (start < 0 || start >= dummyFile.length || end < start)
        return new HttpResponse(null, {
          status: 416,
          headers: { 'Content-Range': 'bytes */' + dummyFile.length },
        });
      return new HttpResponse(dummyFile.slice(start, end + 1), {
        status: 206,
        headers: {
          ...headers,
          'Content-Range': 'bytes ' + start + '-' + end + '/' + dummyFile.length,
        },
      });
    }
    return new HttpResponse(dummyFile, { headers });
  }),
];
