<script lang="ts">
 import {page} from '$app/stores';import {goto} from '$app/navigation';import {onMount} from 'svelte';
 import {api,AdminError} from '$lib/api';import TotpDialog from '$lib/TotpDialog.svelte';import {validTotp,validReason,ticketQuery,securityQuery,auditQuery,requiresTotp,releaseActions,actionNames,rolloutLabel} from '$lib/model';import type {ReleaseStatus,ReleaseAction} from '$lib/model';
 let path='',email='',password='',totp='',error='',message='',pending=false,mounted=false,authenticated=false;
 let q='',status='',category='',severity='',actor='',action='',from='',to='',appId='',releaseId='',userId='',entitlementId='',reason='',ticketId='',reply='',dialogTitle='',dangerous:((code:string)=>Promise<void>)|null=null;
 // TODO: API応答のスキーマ確定後に一覧の行から選択する。任意IDの操作は提供しない。
 let selectedRelease:{id:string;status:ReleaseStatus;paused?:boolean;percent:5|20|100;nextAt:string|null}|null=null;
 const titles:Record<string,string>={'/':'ダッシュボード','/apps':'アプリ一覧・編集','/releases':'リリース管理','/users':'アカウント検索・詳細','/tickets':'問い合わせ','/notices':'お知らせ','/security':'セキュリティ','/audit':'監査ログ','/server-status':'サーバー状態','/legal':'規約管理'};
 onMount(()=>{mounted=true;});
 $: if(mounted){void load($page.url.pathname);}
 async function load(url:string){path=url.replace(/^\/admin/,'').replace(/\/$/,'')||'/';error='';message='';if(path==='/login')return;try{await api('/admin/v1/dashboard');authenticated=true;}catch(e){if(e instanceof AdminError&&e.status===401){authenticated=false;await goto('/admin/login');}else{error=e instanceof Error?e.message:'通信エラー';}}}
 async function run(fn:()=>Promise<void>){if(pending)return;pending=true;error='';message='';try{await fn()}catch(e){if(e instanceof AdminError&&e.status===401){authenticated=false;await goto('/admin/login')}else error=e instanceof Error?e.message:'通信エラー'}finally{pending=false}}
 async function login(){if(!validTotp(totp))return;try{await api('/admin/v1/login','POST',{email,password,totp});authenticated=true;await goto('/admin/')}finally{password='';totp=''}}
 function confirm(title:string,fn:(code:string)=>Promise<void>){dialogTitle=title;dangerous=fn;}
 function releaseAction(a:ReleaseAction){if(!selectedRelease||!releaseActions(selectedRelease.status,selectedRelease.paused).includes(a))return;const id=selectedRelease.id;const send=async(code?:string)=>{await api('/admin/v1/releases/'+encodeURIComponent(id)+'/'+a,'POST',undefined,code);selectedRelease=null;message='操作を受け付けました。状態を再取得してください。';};if(requiresTotp(a))confirm(actionNames[a],send);else void run(()=>send());}
 async function filter(endpoint:string,query:string){await api(endpoint+(query?'?'+query:''));message='応答の表示形式確定待ち';}
</script>
<svelte:head><title>A Store 管理コンソール</title></svelte:head>
{#if error}<p class="error" role="alert">{error}</p>{/if}{#if message}<p role="status">{message}</p>{/if}
{#if path==='/login'}<h1>管理者ログイン</h1><form on:submit|preventDefault={()=>run(login)}><label>メール<input type="email" bind:value={email} required></label><label>パスワード<input type="password" bind:value={password} required></label><label>TOTP<input inputmode="numeric" maxlength="6" autocomplete="one-time-code" bind:value={totp} required></label><button disabled={pending||!validTotp(totp)}>ログイン</button></form>
{:else if authenticated}
 <h1>{titles[path]??'ページがありません'}</h1><button on:click={()=>run(async()=>{await api('/admin/v1/logout','POST');authenticated=false;await goto('/admin/login')})}>ログアウト</button>
 {#if path==='/'}<section><h2>今日の取得数・ダウンロード数</h2><p>応答形式確定待ち</p><h2>未対応チケット・サーバー状態・警告</h2><p>応答形式確定待ち</p></section>
 {:else if path==='/apps'}<section><h2>基本情報・メディア・ジャンル・年齢区分</h2><p>アプリ一覧・登録・編集の応答と入力スキーマ確定待ち。</p><h2>GitHub・自動取込・署名証明書</h2><p>契約確定まで変更操作を提供しません。</p></section>
 {:else if path==='/releases'}<section><h2>取込履歴・検査結果・テスト配信</h2>{#if selectedRelease}<p>状態：{selectedRelease.status}</p><p>段階：{rolloutLabel(selectedRelease.percent,selectedRelease.nextAt).progress}　次回：{rolloutLabel(selectedRelease.percent,selectedRelease.nextAt).next}</p><div class="fixed-actions">{#each releaseActions(selectedRelease.status,selectedRelease.paused) as a}<button on:click={()=>releaseAction(a)} disabled={pending}>{actionNames[a]}</button>{/each}</div>{:else}<p>リリース一覧の応答形式確定待ち（未選択）。</p>{/if}</section>
 {:else if path==='/users'}<form on:submit|preventDefault={()=>run(()=>filter('/admin/v1/users',new URLSearchParams(q?{q}:{}).toString()))}><label>アカウント検索<input bind:value={q}></label><button disabled={pending}>検索</button></form><section><h2>権利・セッション・一時制限</h2><label>理由<textarea bind:value={reason}></textarea></label><button disabled>権利付与</button> <button disabled>権利停止</button><p>{!validReason(reason)?'理由が必要です。':'アカウント・権利IDと入力形式の確定待ち。'}</p></section>
 {:else if path==='/tickets'}<form on:submit|preventDefault={()=>run(()=>filter('/admin/v1/tickets',ticketQuery(status,category)))}><label>状態<input bind:value={status}></label><label>種別<input bind:value={category}></label><button disabled={pending}>絞り込み</button></form><section><h2>返信・状態変更・FAQ化</h2><p>チケット選択・返信入力仕様確定待ち</p><label>返信<textarea bind:value={reply}></textarea></label><button disabled>返信</button></section>
 {:else if path==='/notices'}<section><h2>作成・予約公開</h2><p>入力・応答形式確定待ち</p></section>
 {:else if path==='/security'}<form on:submit|preventDefault={()=>run(()=>filter('/admin/v1/security-events',securityQuery(severity)))}><label>重大度<input bind:value={severity}></label><button disabled={pending}>絞り込み</button></form><section><h2>検知イベント・一時制限</h2><p>イベントの処理・解除の入力形式確定待ち</p><button disabled>解除</button></section>
 {:else if path==='/audit'}<form on:submit|preventDefault={()=>run(()=>filter('/admin/v1/audit-logs',auditQuery({actor,action,from,to})))}><label>操作者<input bind:value={actor}></label><label>操作<input bind:value={action}></label><label>開始日時<input bind:value={from}></label><label>終了日時<input bind:value={to}></label><button disabled={pending}>検索</button></form><button on:click={()=>run(async()=>{await api('/admin/v1/audit-logs/verify');message='検査結果の応答形式確定待ち'})}>改ざん検査結果を取得</button>
 {:else if path==='/server-status'}<section><h2>CPU・メモリ・ディスク・帯域</h2><h2>ダウンロード同時数・ジョブ滞留・バックアップ</h2><p>時系列スキーマ確定待ち（uPlotの描画部品は実装済み）</p></section>
 {:else if path==='/legal'}<section><h2>規約版の登録・公開・同意履歴</h2><p>入力・応答形式確定待ち</p></section>{/if}
{:else if path}<p>管理者セッションを確認しています。</p><a href="/admin/login">ログイン</a>{/if}
{#if dangerous}<TotpDialog title={dialogTitle} execute={dangerous} on:done={()=>dangerous=null} on:close={()=>dangerous=null}/>{/if}
<style>.fixed-actions{position:fixed;bottom:0;left:0;right:0;display:flex;flex-wrap:wrap;gap:8px;justify-content:center;padding:12px;background:white;border-top:1px solid #65758a}.fixed-actions button{min-height:52px;flex:1;max-width:220px}main{padding-bottom:96px}</style>