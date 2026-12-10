import type { DownloadTicket } from '../lib/types';
import { goto } from '$lib/__preview_nav';
export async function saveMockDownload(ticket: DownloadTicket) {
  const response = await fetch(ticket.url, { credentials: 'same-origin' });
  if (!response.ok) throw Error('ダウンロードできませんでした');
  throw Error('確認用ページのため保存はしません（券の発行と取得は成功：' + ticket.filename + '）');
}
export async function navigateMock(path: string) {
  const response = await fetch(path, { credentials: 'same-origin', redirect: 'follow' });
  if (!response.ok && !(response.status >= 300 && response.status < 400))
    throw Error('模擬認証に失敗しました');
  const loc = response.headers.get('Location');
  const dest = new URL(loc ?? response.url, location.origin);
  await goto(dest.pathname + dest.search);
}
