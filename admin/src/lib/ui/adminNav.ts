export const adminLinks = [
  { href: '/admin/', label: 'ダッシュボード', icon: 'home' },
  { href: '/admin/apps', label: 'アプリ', icon: 'search' },
  { href: '/admin/orders', label: '注文', icon: 'library' },
  { href: '/admin/subscriptions', label: 'サブスク', icon: 'library' },
  { href: '/admin/sales', label: '売上', icon: 'library' },
  { href: '/admin/demographics', label: '傾向', icon: 'library' },
  { href: '/admin/users', label: 'アカウント', icon: 'account' },
  { href: '/admin/recoveries', label: 'アカウント復旧', icon: 'account' },
  { href: '/admin/dormant', label: '使われていないアカウント', icon: 'account' },
  { href: '/admin/reviews', label: 'レビュー', icon: 'info' },
  { href: '/admin/games', label: 'ゲーム用サービス', icon: 'library' },
  { href: '/admin/crashes', label: 'クラッシュ', icon: 'info' },
  { href: '/admin/launcher', label: 'ランチャー', icon: 'windows' },
  { href: '/admin/ops', label: '運営の点検', icon: 'library' },
  { href: '/admin/tickets', label: '問い合わせ', icon: 'info' },
  { href: '/admin/notices', label: 'お知らせ', icon: 'bell' },
  { href: '/admin/devices', label: '管理端末', icon: 'account' },
  { href: '/admin/security', label: 'セキュリティ', icon: 'info' },
  { href: '/admin/audit', label: '監査', icon: 'library' },
  { href: '/admin/server', label: 'サーバー状態', icon: 'windows' },
  { href: '/admin/home-display', label: 'ホームと表示', icon: 'home' },
  { href: '/admin/github', label: 'GitHub 連携', icon: 'info' },
  { href: '/admin/legal', label: '規約', icon: 'library' },
];
export function navActive(path: string, href: string) {
  return href === '/admin/'
    ? path === '/admin/' || path === '/admin'
    : path === href || path.startsWith(href + '/');
}
