import type { Faq, LegalDoc, Notice, NoticeKind } from '../lib/types';

const id = (n: number) => '00000000-0000-4000-8000-' + String(n).padStart(12, '0');
const date = (day: number) => new Date(Date.UTC(2026, 11, day, 2)).toISOString();
const noticeRows: [NoticeKind, string, string, string | null, number][] = [
  ['new', '30日王国の模擬公開', '王国の育成をお楽しみください。', 'kingdom30', 8],
  ['update', '30日王国の更新のお知らせ', '操作性を改善した更新版のご案内です。', 'kingdom30', 7],
  ['important', '確認用ストアについて', '掲載情報・件数・日程はすべて架空です。', null, 6],
  [
    'maintenance',
    '定期メンテナンスのご案内',
    '12月9日午前4時からの作業を想定しています。',
    null,
    5,
  ],
  ['incident', 'ダウンロード混雑の復旧', '一時的な混雑から復旧した想定のお知らせです。', null, 4],
  [
    'sale',
    '記念セールの表示例',
    'セール告知の表示確認用です。実際の割引や販売はありません。',
    null,
    3,
  ],
  ['new', 'ストアの新着情報', '新しい作品を紹介する画面の確認用です。', null, 2],
  ['update', 'ヘルプの内容を更新', '入手方法と問い合わせ手順の説明を更新した想定です。', null, 1],
];

export const notices: Notice[] = noticeRows.map(([kind, title, body, app_slug, day], i) => ({
  id: id(20 + i),
  kind,
  title,
  body_md: '【模擬】' + body,
  app_slug,
  published_at: date(day),
}));

const faqRows: [string, string, string, string | null][] = [
  ['login', 'ログインできない場合', 'メールアドレスを確認してください。', null],
  ['verify-email', '確認メールが届かない', '迷惑メールフォルダと登録先を確認してください。', null],
  ['download', 'ダウンロードできない', '対応OSと空き容量、通信環境を確認してください。', null],
  ['library', '入手済みアプリの確認', 'ログイン後、ライブラリから確認できます。', null],
  ['password-reset', 'パスワードを忘れた', 'ログイン画面から再設定を申し込んでください。', null],
  ['contact', '問い合わせの方法', '問い合わせ画面で対象アプリと内容を指定してください。', null],
  [
    'kingdom-start',
    '30日王国：はじめかた',
    '新しい王国を選び、チュートリアルに従います。',
    'kingdom30',
  ],
  [
    'kingdom-save',
    '30日王国：セーブについて',
    '保存が完了してからアプリを終了してください。',
    'kingdom30',
  ],
  [
    'kingdom-resources',
    '30日王国：資源が足りない',
    '施設と資源の収集状況を確認してください。',
    'kingdom30',
  ],
  [
    'kingdom-update',
    '30日王国：更新方法',
    'ストアの詳細画面から対応する最新版を確認します。',
    'kingdom30',
  ],
  [
    'kingdom-sound',
    '30日王国：音が出ない',
    '端末の音量とゲーム内の音量を確認してください。',
    'kingdom30',
  ],
  [
    'kingdom-report',
    '30日王国：不具合の報告',
    '発生した場面と利用環境を問い合わせに記載してください。',
    'kingdom30',
  ],
];

export const faqs: Faq[] = faqRows.map(([slug, title, body, app_slug]) => ({
  slug,
  title,
  body_md: '【模擬】' + body,
  app_slug,
}));

const legalRows: [LegalDoc['kind'], string, [string, string][]][] = [
  [
    'terms',
    '利用規約',
    [
      ['適用範囲', 'この例文はストアの利用条件を確認するためのものです。'],
      ['アカウント', '登録情報を適切に管理し、他の利用者になりすまさないことを想定しています。'],
      ['禁止事項', '不正アクセスや配布物の改変による迷惑行為を禁止する想定です。'],
      ['利用条件の変更', '正式な規約の改定と再同意の表示を確認するための段落です。'],
    ],
  ],
  [
    'privacy',
    'プライバシーポリシー',
    [
      ['取得する情報', 'メールアドレスや利用履歴の項目を表示する例です。'],
      ['利用目的', '認証、配布管理、問い合わせ対応に用いる場合の説明例です。'],
      ['保管と委託', '実際の管理方法や委託先は正式文書で案内する想定です。'],
      ['問い合わせ', '開示請求などの窓口を記載するための表示例です。'],
    ],
  ],
  [
    'tokushoho',
    '特定商取引法に基づく表記',
    [
      ['事業者情報', '事業者名・連絡先の掲載箇所を確認する模擬表記です。'],
      [
        '価格・支払い',
        '有料販売時の価格や支払方法の案内を想定しています。現時点で実際の販売はありません。',
      ],
      ['提供時期', 'ダウンロード商品の提供条件を記載する例です。'],
      ['返品条件', '正式な条件は公開時の文書で案内します。'],
    ],
  ],
  [
    'refund',
    '返金規定',
    [
      ['対象', '返金制度の表示を確認するための例です。実際の決済は発生しません。'],
      ['申請方法', '購入履歴と問い合わせ窓口を案内する場合の記載例です。'],
      ['確認と対応', '正式な返金条件・手続・期限は本番の規定に従う想定です。'],
    ],
  ],
  [
    'license',
    'ライセンス規約',
    [
      ['利用許諾', '配布アプリを利用する範囲を示す例文です。'],
      ['禁止行為', '無断再配布などを制限する条件の表示例です。'],
      ['権利の帰属', '著作権や第三者ライセンスの説明を掲載する想定です。'],
      ['個別条件', 'アプリごとの正式なライセンスを確認するための段落です。'],
    ],
  ],
];

export const legal: LegalDoc[] = legalRows.map(([kind, title, sections], i) => ({
  document_id: id(10 + i),
  kind,
  version: 'mock',
  body_md:
    '# ' +
    title +
    '（模擬）\n\n' +
    sections.map(([heading, body]) => '## ' + heading + '\n\n' + body).join('\n\n'),
  published_at: date(8),
  requires_consent: i < 2,
}));
