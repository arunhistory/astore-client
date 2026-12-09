import adapter from '@sveltejs/adapter-static';
import { rmSync } from 'node:fs';

const output = adapter({ fallback: 'index.html' });
export default {
  kit: {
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
