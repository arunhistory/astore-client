<script lang="ts">
 import MetricChart from './MetricChart.svelte';
 // UI内部の表示形式。APIのフィールド名・配列形式を定義するものではない。
 export let metrics:{label:string;value:string;points?:[number[],number[]]}[]=[];
 export let unavailable=false;
 const expected=['CPU','メモリ','ディスク','帯域','ダウンロード同時数','ジョブ滞留','バックアップ結果'];
</script>
{#if unavailable}<p role="status">サーバー状態のAPI応答形式確定待ち</p>{/if}
<div class="cards">{#each expected as label}{@const metric=metrics.find(m=>m.label===label)}<article><h2>{label}</h2><p>{metric?.value??'未取得'}</p>{#if metric?.points}<MetricChart {label} points={metric.points}/>{/if}</article>{/each}</div>