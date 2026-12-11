import adapter from '@sveltejs/adapter-static';
import { rmSync } from 'node:fs';

const output = adapter({ fallback: 'index.html' });
export default {
  kit: {
    // SvelteKit の起動用インラインスクリプトだけをハッシュで許可する（nginx の CSP と二重に効く）。
    csp: { mode: 'hash', directives: { 'script-src': ['self'] } },
    adapter: {
      ...output,
      async adapt(builder) {
        await output.adapt(builder);
        // 静的な模擬画像も配布成果物に含めない。
        rmSync('build/mock', { recursive: true, force: true });
      },
    },
  },
};
