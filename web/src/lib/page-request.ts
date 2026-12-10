import { error } from '@sveltejs/kit';
import { ApiError } from './api';
import { request } from './session';

// 画面読み込み専用。フォーム操作で使うAPIの例外は変えない。
export const pageRequest: typeof request = async (path, init, options) => {
  try {
    return await request(path, init, options);
  } catch (cause) {
    if (cause instanceof ApiError && cause.status === 404) {
      error(404, 'ページが見つかりません');
    }
    error(500, '問題が発生しました');
  }
};
