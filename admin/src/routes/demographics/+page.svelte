<script lang="ts">
  import { onMount } from 'svelte';
  import { request, errorMessage } from '$lib/session';
  import { ages, genders, ageLabel, countLabel, statsPath, type Filter, type Cells, type Cell, type Top, type Point, type Granularity } from '$lib/demographics';
  import type { PageData } from './$types';
  export let data: PageData;
  const now = new Date(Date.now()+9*3600000);
  let filter:Filter = {from:new Date(now.getTime()-30*86400000).toISOString().slice(0,10),to:now.toISOString().slice(0,10),metric:'acquires',app_id:''};
  let active = {...filter};
  let granularity:Granularity = 'day';
  let cells:Cells | null = null;
  let top:Top[] = [];
  let points:Point[] = [];
  let selected:Cell | null = null;
  let error = '';
  let busy = false;
  let generation = 0;
  let topGeneration = 0;
  let seriesGeneration = 0;
  async function series() {
    const id = ++seriesGeneration;
    points = [];
    try {
      const result = await request<Point[]>(statsPath(active,'/series',{granularity,...(selected ? {age_band:selected.age_band,gender:selected.gender}: {})}));
      if (id===seriesGeneration) points = result;
    } catch(e) { if(id===seriesGeneration) error=errorMessage(e); }
  }
  async function load() {
    const id=++generation;
    ++topGeneration; ++seriesGeneration;
    active={...filter}; selected=null; top=[]; points=[]; cells=null; busy=true; error='';
    try {
      const result=await request<Cells>(statsPath(active));
      if(id!==generation) return;
      cells=result;
      await series();
    } catch(e) { if(id===generation) error=errorMessage(e); }
    finally { if(id===generation) busy=false; }
  }
  async function choose(cell:Cell) {
    const id=++topGeneration;
    selected=cell; top=[]; error='';
    void series();
    try {
      const result=await request<Top[]>(statsPath(active,'/top',{age_band:cell.age_band,gender:cell.gender,limit:'20'}));
      if(id===topGeneration) top=result;
    } catch(e) {if(id===topGeneration) error=errorMessage(e);}
  }
  onMount(() => {void load();});
  $: maximum=Math.max(1,...(cells?.cells.map(c=>c.count??0)??[]));
  $: seriesMax=Math.max(1,...points.map(p=>p.count??0));
</script>
<h1>傾向</h1>
<form on:submit|preventDefault={load}>
  <label>開始日<input type="date" bind:value={filter.from} required /></label>
  <label>終了日<input type="date" bind:value={filter.to} required /></label>
  <label>指標<select bind:value={filter.metric}><option value="acquires">入手</option><option value="downloads">ダウンロード</option></select></label>
  <label>アプリ<select bind:value={filter.app_id}><option value="">全アプリ</option>{#each data.apps as app (app.id)}<option value={app.id}>{app.name}</option>{/each}</select></label>
  <button disabled={busy}>集計する</button>
</form>
{#if error}<p role="alert">{error}</p>{/if}
{#if cells}
  <p>合計：{cells.total}件 / — は非表示</p>
  <div class="scroll"><table><thead><tr><th>年代</th>{#each genders as g}<th>{g[1]}</th>{/each}</tr></thead>
  <tbody>{#each ages as age}<tr><th>{age[1]}</th>{#each genders as g}
    {@const cell = cells.cells.find(c=>c.age_band===age[0] && c.gender===g[0])}
    <td><button type="button" aria-label={age[1]+' '+g[1]+' '+countLabel(cell?.count)}
       style:background-color={cell?.count == null ? 'transparent' : 'rgba(0,108,251,'+(0.08+0.45*cell.count/maximum)+')'}
       disabled={!cell} on:click={()=>cell && choose(cell)}>{countLabel(cell?.count)}</button></td>
  {/each}</tr>{/each}</tbody></table></div>
{/if}
{#if selected}<section><h2>人気アプリ 上位20件</h2><p>{ageLabel(selected.age_band)} / {genders.find(g=>g[0]===selected?.gender)?.[1]}</p>
  <ol>{#each top as app (app.app_id)}<li><a href={'/admin/apps/'+app.app_id}>{app.name}</a>：{countLabel(app.count)}</li>{/each}</ol>
</section>{/if}
<section><h2>推移</h2>
  <label>集計単位<select bind:value={granularity} on:change={series}><option value="day">日</option><option value="week">週</option><option value="month">月</option></select></label>
  <div class="scroll"><table><thead><tr><th>期間</th><th>件数</th><th>推移</th></tr></thead><tbody>
    {#each points as point (point.period)}<tr><th>{point.period}</th><td>{countLabel(point.count)}</td><td>{#if point.count!==null}<meter min="0" max={seriesMax} value={point.count}>{point.count}</meter>{:else}—{/if}</td></tr>{/each}
  </tbody></table></div>
</section>
<style>.scroll{overflow-x:auto;max-width:100%}table{border-collapse:collapse;width:100%}th,td{padding:.4rem;text-align:center;white-space:nowrap}td button{width:100%;min-width:3rem}meter{width:100%;min-width:5rem}</style>
