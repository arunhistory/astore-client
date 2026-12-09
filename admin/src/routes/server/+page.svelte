<script lang="ts">
  import { dateLabel, timeLabel } from '$lib/format';
  import MetricChart from '$lib/MetricChart.svelte';
  import type { PageData } from './$types';
  import type { ServerStatus } from '$lib/types';
  export let data: PageData;
  const metrics: [keyof Omit<ServerStatus['series'][number], 'at'>, string][] = [
    ['load1', 'CPU負荷'],
    ['mem_avail_mb', '空きメモリ MB'],
    ['disk_free_pct', 'ディスク空き %'],
    ['dl_active', 'ダウンロード同時数'],
    ['dl_busy', '混雑'],
    ['api_req', 'API要求'],
    ['api_5xx', 'API 5xx'],
  ];
</script>

<h1>サーバー状態</h1>
<a href="/admin/server?range=24h">24時間</a> / <a href="/admin/server?range=7d">7日</a>
<dl>
  {#each Object.entries(data.result.now) as [key, value] (key)}<dt>{key}</dt>
    <dd>{value}</dd>{/each}
</dl>
{#each metrics as [key, label] (key)}
  <section>
    {#key data.result.series}<MetricChart
        {label}
        points={[
          data.result.series.map((p) => Date.parse(p.at) / 1000),
          data.result.series.map((p) => p[key]),
        ]}
      />{/key}
  </section>
{/each}
<h2>バックアップ</h2>
<p>
  {data.result.backup.last_success_at ? timeLabel(data.result.backup.last_success_at) : '未実行'} / {data
    .result.backup.last_error ?? 'エラーなし'}
</p>
<p>証明書期限：{dateLabel(data.result.cert_expires_at)}</p>
