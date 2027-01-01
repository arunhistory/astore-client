const japan = 'Asia/Tokyo';
export function dateLabel(value: string | null | undefined) {
  if (!value) return '—';
  const date = new Date(value);
  if (!Number.isFinite(date.getTime())) return '—';
  return new Intl.DateTimeFormat('ja-JP', {
    timeZone: japan,
    year: 'numeric',
    month: 'long',
    day: 'numeric',
  }).format(date);
}
export function timeLabel(value: string | null | undefined) {
  if (!value) return '—';
  const date = new Date(value);
  if (!Number.isFinite(date.getTime())) return '—';
  const day = new Intl.DateTimeFormat('ja-JP', {
    timeZone: japan,
    month: 'long',
    day: 'numeric',
  }).format(date);
  const time = new Intl.DateTimeFormat('ja-JP', {
    timeZone: japan,
    hour: 'numeric',
    minute: '2-digit',
    hourCycle: 'h23',
  }).format(date);
  return day + ' ' + time.replace(/^0(?=\d)/, '');
}
export function sizeLabel(bytes: number | null | undefined) {
  if (bytes == null) return '—';
  if (bytes >= 1e9) return (bytes / 1e9).toFixed(1) + ' GB';
  return (bytes / 1e6).toFixed(bytes < 1e6 ? 1 : 0) + ' MB';
}
export function osLabel(os: string) {
  return (
    (
      {
        android: 'Android',
        windows: 'Windows',
        mac: 'Mac',
        iphone: 'iPhone',
        unknown: '不明',
      } as Record<string, string>
    )[os] ?? os
  );
}
export function ageLabel(age: string) {
  return age === 'all' ? '全年齢' : age + '歳以上';
}
export function priceLabel(price: number | null) {
  return price === null ? '無料' : '¥' + price.toLocaleString('ja-JP');
}
export function genreLabel(id: string, genres: { id: string; name: string }[]) {
  return genres.find((genre) => genre.id === id)?.name ?? '不明なジャンル';
}
export const iconColors = Array.from({ length: 6 }, (_, i) => '--c-fallback-' + (i + 1));
export function iconColor(slug: string) {
  const sum = Array.from(slug).reduce((total, char) => total + char.charCodeAt(0), 0);
  return iconColors[sum % iconColors.length];
}

export function noticeLabel(kind: string) {
  return (
    (
      {
        new: '新着',
        update: '更新',
        sale: 'セール',
        incident: '障害',
        maintenance: 'メンテナンス',
        important: '重要',
      } as Record<string, string>
    )[kind] ?? kind
  );
}
export function legalLabel(kind: string) {
  return (
    (
      {
        terms: '利用規約',
        privacy: 'プライバシーポリシー',
        tokushoho: '特商法表記',
        refund: '返金規定',
        license: 'ライセンス規約',
        guidelines: '利用ガイドライン',
      } as Record<string, string>
    )[kind] ?? kind
  );
}
