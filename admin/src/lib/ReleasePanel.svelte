<script lang="ts">
 import {releaseActions,actionNames,rolloutLabel} from './model';import type {ReleaseAction,ReleaseStatus} from './model';
 // 画面内部モデル。APIのJSON形式とは独立している。
 export type ReleaseView={id:string;status:ReleaseStatus;name:string;platform:string;paused?:boolean;percent:5|20|100|null;nextAt:string|null;rejectReason?:string;restoreAvailable?:boolean};
 export let releases:ReleaseView[]=[];export let busy=false;export let unavailable=false;export let execute:(id:string,action:ReleaseAction)=>void;
 let selectedId='';$: selected=releases.find(r=>r.id===selectedId);
 $: buttons=selected?releaseActions(selected.status,selected.paused).filter(a=>a!=='rollback'||selected?.restoreAvailable===true):[];
</script>
<section aria-labelledby="release-heading"><h2 id="release-heading">取込履歴・検査結果・テスト配信</h2>
 {#if unavailable}<p role="status">リリース一覧のAPI応答形式確定待ち</p>{:else if releases.length===0}<p>リリースがありません</p>{:else}
 <label>対象リリース<select bind:value={selectedId} disabled={busy}><option value="">選択してください</option>{#each releases as r (r.id)}<option value={r.id}>{r.name} / {r.platform} / {r.status}</option>{/each}</select></label>
 {/if}
 {#if selected}<dl><dt>バージョン</dt><dd>{selected.name}</dd><dt>OS</dt><dd>{selected.platform}</dd><dt>状態</dt><dd>{selected.status}</dd>{#if selected.rejectReason}<dt>検査結果</dt><dd>{selected.rejectReason}</dd>{/if}
 {#if selected.percent!==null}<dt>段階公開</dt><dd><progress value={selected.percent} max="100" aria-label="段階公開"></progress> {rolloutLabel(selected.percent,selected.nextAt).progress}</dd><dt>次回</dt><dd>{rolloutLabel(selected.percent,selected.nextAt).next}</dd>{/if}</dl>
 {#if buttons.length>0}<div class="fixed-actions" aria-label="リリース操作">{#each buttons as action}<button disabled={busy} on:click={()=>{if(selected)execute(selected.id,action)}}>{actionNames[action]}</button>{/each}</div>{/if}
 {/if}
</section>
<style>.fixed-actions{position:fixed;bottom:0;left:0;right:0;display:flex;flex-wrap:wrap;gap:8px;justify-content:center;padding:12px max(12px,env(safe-area-inset-right)) max(12px,env(safe-area-inset-bottom)) max(12px,env(safe-area-inset-left));background:white;border-top:1px solid #65758a;z-index:2}.fixed-actions button{min-height:52px;flex:1;max-width:220px}dd{margin:0 0 12px}progress{max-width:100%}</style>