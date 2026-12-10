// 確認用（プレビュー）：Service Worker が使えない環境向けに fetch を差し替えて模擬応答を返す
import { getResponse } from 'msw';
import { handlers } from './handlers';
import { goto } from '$lib/__preview_nav';
let started = false;
export async function startMock() {
  if (started) return;
  started = true;
  const original = window.fetch.bind(window);
  window.fetch = async (input: RequestInfo | URL, init?: RequestInit) => {
    const request = new Request(input, init);
    const p = new URL(request.url).pathname;
    if (p.startsWith('/v1/') || p.startsWith('/admin/v1/') || p.startsWith('/dl/')) {
      const res = await getResponse(handlers, request);
      if (res) return res;
      return new Response(JSON.stringify({ error: { code: 'not_found', message: '模擬APIに未定義です', retry_after: null } }), { status: 404, headers: { 'Content-Type': 'application/json' } });
    }
    return original(input, init);
  };
  // 確認用の案内帯（ログイン情報と、ストア⇔管理画面の切替リンク）。画面の一番上に置く
  const isAdmin = location.pathname.includes('/admin/');
  const bar = document.createElement('div');
  bar.style.cssText =
    'position:relative;z-index:9999;background:#006cfb;color:#fff;' +
    'font:13px/1.5 sans-serif;padding:6px 10px;display:flex;gap:10px;flex-wrap:wrap;align-items:center';
  const info = document.createElement('span');
  info.textContent = isAdmin
    ? '確認用（模擬データ）管理：mock@example.test / fixture-only-pass / TOTP 123456'
    : '確認用（模擬データ）ログイン：library@example.test / fixture-only-pass';
  const link = document.createElement('a');
  link.href = new URL(isAdmin ? '../index.html' : 'admin/index.html', location.href).href;
  link.textContent = isAdmin ? '→ ストア側へ' : '→ 管理画面へ';
  link.style.cssText = 'color:#fff;font-weight:bold';
  bar.append(info, link);
  // 画面の一番上に置く（下に固定すると、スマホ幅で下のメニューを隠してしまう）
  document.body.prepend(bar);
  // 確認用の枠では confirm が使えないため、常に「はい」とする
  window.confirm = () => true;
  // 画面の中で作られるリンク（下のメニューのホームなど、href="/..."）は、
  // 公開場所の一番上（別のサイト）へ飛んでしまうので、画面内の移動に変える
  document.addEventListener(
    'click',
    (e) => {
      if (e.defaultPrevented || e.button !== 0 || e.metaKey || e.ctrlKey || e.shiftKey || e.altKey) return;
      const a = (e.target as Element | null)?.closest?.('a[href]') as HTMLAnchorElement | null;
      if (!a || a.target === '_blank' || a.hasAttribute('download')) return;
      const href = a.getAttribute('href') ?? '';
      if (!href.startsWith('/') || href.startsWith('//')) return;
      if (/^\/(v1|admin\/v1|dl)\//.test(href)) return;
      e.preventDefault();
      e.stopPropagation();
      void goto(isAdmin ? href.replace(/^\/admin(?=\/|$)/, '') || '/' : href);
    },
    true,
  );
  // GET フォーム（検索など）を画面内の移動に変える
  document.addEventListener('submit', (e) => {
    const form = e.target as HTMLFormElement;
    const action = form.getAttribute('action');
    if (!action || !action.startsWith('/') || (form.method && form.method.toLowerCase() !== 'get')) return;
    e.preventDefault();
    const q = new URLSearchParams(new FormData(form) as unknown as Record<string, string>).toString();
    void goto(action + (q ? '?' + q : ''));
  }, true);
}
