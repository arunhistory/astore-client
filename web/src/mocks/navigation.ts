import type { DownloadTicket } from '../lib/types';

// MSWのブラウザ環境ではページ移動型の要求が捕捉されない場合があるため、
// モックモードだけで同じ券URLをfetchして実際のファイル保存を行う。
export async function saveMockDownload(ticket: DownloadTicket) {
  const response = await fetch(ticket.url, { credentials: 'same-origin' });
  if (!response.ok) throw Error('ダウンロードできませんでした');
  const blob = await response.blob();
  const url = URL.createObjectURL(blob);
  const link = document.createElement('a');
  link.href = url;
  link.download = ticket.filename;
  document.body.append(link);
  link.click();
  link.remove();
  setTimeout(() => URL.revokeObjectURL(url), 1000);
}
export async function navigateMock(path: string) {
  const response = await fetch(path, { credentials: 'same-origin' });
  if (!response.ok) throw Error('模擬認証に失敗しました');
  const destination = new URL(response.url, location.origin);
  if (destination.origin !== location.origin) throw Error('模擬遷移先が不正です');
  location.href = destination.pathname + destination.search + destination.hash;
}
