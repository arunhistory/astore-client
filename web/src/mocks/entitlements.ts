import { http, HttpResponse } from 'msw';
import {
  demo,
  detail,
  productId,
  fileIds,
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
import type { Platform, LibraryItem } from '../lib/types';

type State = Awaited<ReturnType<typeof readState>>;
function eligible(state: State) {
  if (!state.logged) return error(401, 'unauthenticated', 'ログインしてください');
  if (!state.user.email_verified) return error(403, 'email_unverified', 'メールを確認してください');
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
    if (b.product_id !== productId) return error(404, 'not_found', '見つかりません');
    state.owned = true;
    state.acquiredAt ??= now();
    save(state);
    return HttpResponse.json({
      entitlement_id: id(50),
      product_id: productId,
      acquired_at: state.acquiredAt,
    });
  }),
  http.get('/v1/library', async ({ request }) => {
    const denied = guard(request);
    if (denied) return denied;
    const state = await readState();
    if (!state.logged) return error(401, 'unauthenticated', 'ログインしてください');
    const app = await detail(true);
    const items: LibraryItem[] = state.owned
      ? [
          {
            app: { slug: demo.slug, name: demo.name, icon_url: demo.icon_url },
            products: app.products.map(({ id, sku, name, platforms }) => ({
              id,
              sku,
              name,
              platforms,
            })),
            builds: app.builds,
            acquired_at: state.acquiredAt ?? now(),
          },
        ]
      : [];
    return HttpResponse.json({ items });
  }),
  http.post('/v1/downloads', async ({ request }) => {
    const denied = guard(request);
    if (denied) return denied;
    const state = await readState();
    const blocked = eligible(state);
    if (blocked) return blocked;
    if (!state.owned) return error(403, 'no_entitlement', 'このアプリを入手していません');
    const b = (await request.json()) as { release_file_id: string };
    const platform = (Object.keys(fileIds) as Platform[]).find(
      (p) => fileIds[p] === b.release_file_id,
    );
    if (!platform) return error(404, 'not_found', '見つかりません');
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
