import { expect, it, vi } from 'vitest';
import { render } from 'svelte/server';
import { get } from 'svelte/store';
import { api } from './api';
import { loadPublicConfig, publicConfig } from './features';
import StoreBrand from './ui/StoreBrand.svelte';

it('WP15-V01 ヘッダーは公開設定のストア名を表示する', async () => {
  const previous = get(publicConfig);
  const config = { ...previous, store_name: '確認用ストア' };
  const fetcher = vi.fn<typeof fetch>(async () => new Response(JSON.stringify(config)));
  try {
    await loadPublicConfig((path, init, opts) => api(path, init, { ...opts, fetcher }));
    expect(fetcher).toHaveBeenCalledWith('/v1/config', expect.any(Object));
    const { body } = render(StoreBrand);
    expect(body).toContain('確認用ストア');
    expect(body).not.toContain('PenACE.oc');
  } finally {
    publicConfig.set(previous);
  }
});
