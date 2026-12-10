import { sveltekit } from '@sveltejs/kit/vite';
import { defineConfig } from 'vite';
import type { Plugin } from 'vite';
// プレビュー（模擬データ）ビルド専用。preview/build.sh が上書きして使う。本番ビルドには使わない。
function previewRewrite(): Plugin {
  return {
    name: 'preview-rewrite',
    enforce: 'pre',
    transform(code, id) {
      const p = id.replace(/\\/g, '/');
      if (p.includes('/src/mocks/') && /\.ts$/.test(p.split('?')[0])) {
        // 模擬データの画像は、公開場所の下でも読めるよう相対パスにする
        const mocked = code.replace(/(["'`])\/mock\//g, '$1./mock/');
        return mocked === code ? undefined : mocked;
      }
      if (!p.includes('/src/') || p.includes('__preview')) return;
      if (!/\.(svelte|ts)$/.test(p.split('?')[0])) return;
      let out = code.replace(
        /import \{ goto \} from '\$app\/navigation';/g,
        "import { goto } from '$lib/__preview_nav';",
      );
      out = out.replace(/href=(\{?)(['"`])(?:\/admin)?\/(?!v1\/|admin\/v1\/|dl\/)/g, 'href=$1$2#/');
      out = out.replace(/redirect\((\d+), (['"`])(?:\/admin)?\//g, 'redirect($1, $2#/');
      // ハッシュ方式では url.pathname が公開場所（/astore-client/ など）のままなので、
      // スマホ判定は # の後ろの道筋で行う（そうしないと案内ページへの切り替えが終わらない）
      out = out.replace(
        /mobileRedirect\(url\.pathname,/g,
        "mobileRedirect((url.hash.startsWith('#/') ? url.hash.slice(1).split('?')[0] : url.pathname),",
      );
      out = out.replace(/(["'`(])(?:\/admin)?\/brand\//g, '$1./brand/');
      return out === code ? undefined : out;
    },
  };
}
export default defineConfig({ plugins: [previewRewrite(), sveltekit()] });
