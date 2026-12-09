import { sveltekit } from '@sveltejs/kit/vite';
import { defineConfig } from 'vitest/config';
import type { Plugin } from 'vite';
import { copyFileSync, mkdirSync } from 'node:fs';
import { readFile } from 'node:fs/promises';
import { createRequire } from 'node:module';
const require = createRequire(import.meta.url);
function mockWorker(): Plugin {
  return {
    name: 'mock-worker',
    configureServer(server) {
      server.middlewares.use('/admin/mockServiceWorker.js', async (req, res, next) => {
        if (req.method !== 'GET' && req.method !== 'HEAD') return next();
        try {
          const content = await readFile(require.resolve('msw/mockServiceWorker.js'));
          res.setHeader('Content-Type', 'application/javascript');
          res.setHeader('Cache-Control', 'no-store');
          res.end(content);
        } catch (e) {
          next(e);
        }
      });
    },
  };
}
function rejectMockBundle(): Plugin {
  return {
    name: 'reject-mock-bundle',
    apply: 'build',
    generateBundle(...[, bundle]) {
      for (const [name, output] of Object.entries(bundle)) {
        if (name.includes('mockServiceWorker'))
          this.error('モックService Workerが本番成果物に含まれています');
        if (output.type === 'chunk') {
          for (const id of Object.keys(output.modules)) {
            const path = id.replace(/\\/g, '/');
            if (
              path.includes('/src/mocks/') ||
              path.includes('/node_modules/msw/') ||
              path.includes('/node_modules/@mswjs/')
            )
              this.error('モックモジュールが本番成果物に含まれています: ' + path);
          }
        }
      }
    },
  };
}
export default defineConfig(({ mode, command }) => {
  // 正本のブランド素材をそのまま配布用ディレクトリへ同期する。
  mkdirSync(new URL('./static/brand/', import.meta.url), { recursive: true });
  const assets = [
    ['astore-logo.svg', 'brand/astore-logo.svg'],
    ['astore-icon.svg', 'brand/astore-icon.svg'],
    ['astore-icon-180.png', 'brand/astore-icon-180.png'],
    ['favicon.ico', 'favicon.ico'],
    ['astore-icon.svg', 'favicon.svg'],
  ];
  for (const [source, target] of assets) {
    copyFileSync(
      new URL('../brand/' + source, import.meta.url),
      new URL('./static/' + target, import.meta.url),
    );
  }
  if (command === 'build' && mode === 'mock')
    throw new Error('mockモードでは配布用ビルドを作成できません');
  return {
    plugins: [sveltekit(), ...(mode === 'mock' ? [mockWorker()] : [rejectMockBundle()])],
    test: { include: ['src/**/*.test.ts'] },
  };
});

