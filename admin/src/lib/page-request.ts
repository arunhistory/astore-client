import { error } from '@sveltejs/kit';
import { AdminError } from './api';
import { request } from './session';

// 画面読み込み専用。フォーム操作や再認証の例外はそのまま扱う。
export const pageRequest: typeof request = async (path, method, body) => {
  try {
    return await request(path, method, body);
  } catch (cause) {
    if (cause instanceof AdminError && cause.status === 404) {
      error(404, 'ページが見つかりません');
    }
    error(500, '問題が発生しました');
  }
};
