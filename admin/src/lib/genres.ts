export const genres = [
  { id: 'game', name: 'ゲーム' },
  { id: 'tool', name: 'ツール' },
  { id: 'productivity', name: '仕事効率化' },
  { id: 'education', name: '教育' },
  { id: 'entertainment', name: 'エンタメ' },
  { id: 'music', name: '音楽' },
  { id: 'lifestyle', name: 'ライフスタイル' },
  { id: 'health', name: '健康' },
  { id: 'finance', name: 'お金' },
  { id: 'other', name: 'その他' },
] as const;

export function validGenre(id: string) {
  return genres.some((genre) => genre.id === id);
}
