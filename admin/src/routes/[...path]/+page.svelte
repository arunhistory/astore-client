<script lang="ts">
 import {page} from '$app/stores';import {goto} from '$app/navigation';import {onMount} from 'svelte';
 import {api,AdminError,endpoints,performReleaseAction} from '$lib/api';import TotpDialog from '$lib/TotpDialog.svelte';import ReleasePanel from '$lib/ReleasePanel.svelte';import ReasonForm from '$lib/ReasonForm.svelte';import TicketReply from '$lib/TicketReply.svelte';import StatusPanel from '$lib/StatusPanel.svelte';import {validTotp,validReason,ticketQuery,securityQuery,auditQuery,requiresTotp,releaseActions,actionNames,rolloutLabel} from '$lib/model';import type {ReleaseStatus,ReleaseAction} from '$lib/model';
 let path='',email='',password='',totp='',error='',message='',pending=false,mounted=false,authenticated=false;let generation=0;
 let q='',status='',category='',severity='',actor='',action='',from='',to='',dialogTitle='',dangerous:((code:string)=>Promise<void>)|null=null;
 // TODO: APIの応答契約確定後、画面内部モデルに変換する。
 const titles:Record<string,string>={'/':'ダッシュボード','/apps':'アプリ一覧・編集','/releases':'リリース管理','/users':'アカウント検索・詳細','/tickets':'問い合わせ','/notices':'お知らせ','/security':'セキュリティ','/audit':'監査ログ','/server-status':'サーバー状態','/legal':'規約管理'};
 onMount(()=>{mounted=true;});
 $: if(mounted){void load($page.url.pathname);}
 async function load(url:string){const seq=++generation;path=url.replace(/^\/admin/,'').replace(/\/$/,'')||'/';error='';message='';dangerous=null;if(path==='/login'){authenticated=false;return;}try{await api(endpoints.dashboard);if(seq!==generation)return;authenticated=true;}catch(e){if(seq!==generation)return;if(e instanceof AdminError&&e.status===401){await expire();return;}error=e instanceof Error?e.message:'通信エラー';if(!authenticated)return;}}
 async function expire(){authenticated=false;dangerous=null;await goto('/admin/login');}
 async function run(fn:()=>Promise<void>){if(pending)return;pending=true;error='';message='';try{await fn()}catch(e){if(e instanceof AdminError&&e.status===401&&path!=='/login'){await expire()}else error=e instanceof Error?e.message:'通信エラー'}finally{pending=false}}
 async function login(){if(!validTotp(totp))return;try{await api('/admin/v1/login','POST',{email,password,totp});authenticated=true;await goto('/admin/')}finally{password='';totp=''}}
 function confirm(title:string,fn:(code:string)=>Promise<void>){dialogTitle=title;dangerous=fn;}
 function releaseAction(id:string,a:ReleaseAction){if(!authenticated||pending||dangerous)return;const send=async(code?:string)=>{await performReleaseAction(id,a,code);message='操作を受け付けました。最新状態を取得してください。';};if(requiresTotp(a))confirm(actionNames[a],send);else void run(()=>send());}
 async function filter(endpoint:string,query:string){await api(endpoint+(query?'?'+query:''));message='応答の表示形式確定待ち';}
</script>
<svelte:head><title>A Store 管理コンソール</title></svelte:head>
{#if error}<p class="error" role="alert">{error}</p>{/if}{#if message}<p role="status">{message}</p>{/if}
{#if path==='/login'}<h1>管理者ログイン</h1><form on:submit|preventDefault={()=>run(login)}><label>メール<input type="email" bind:value={email} required></label><label>パスワード<input type="password" bind:value={password} required></label><label>TOTP<input inputmode="numeric" maxlength="6" autocomplete="one-time-code" bind:value={totp} required></label><button disabled={pending||!validTotp(totp)}>ログイン</button></form>
{:else if authenticated}
 <h1>{titles[path]??'ページがありません'}</h1><button on:click={()=>run(async()=>{await api('/admin/v1/logout','POST');authenticated=false;await goto('/admin/login')})}>ログアウト</button>
 {#if path==='/'}<section><h2>今日の取得数・ダウンロード数</h2><p>応答形式確定待ち</p><h2>未対応チケット・サーバー状態・警告</h2><p>応答形式確定待ち</p></section>
 {:else if path==='/apps'}<section><h2>基本情報・メディア・ジャンル・年齢区分</h2><p>アプリ一覧・登録・編集の応答と入力スキーマ確定待ち。</p><h2>GitHub・自動取込・署名証明書</h2><p>契約確定まで変更操作を提供しません。</p></section>
 {:else if path==='/releases'}<ReleasePanel releases={[]} unavailable busy={pending} execute={releaseAction}/>
 {:else if path==='/users'}<form on:submit|preventDefault={()=>run(()=>filter('/admin/v1/users',new URLSearchParams(q?{q}:{}).toString()))}><label>アカウント検索<input bind:value={q}></label><button disabled={pending}>検索</button></form><section><h2>権利・セッション・一時制限</h2><ReasonForm action="grant" execute={()=>{}}/><ReasonForm action="revoke" execute={()=>{}}/></section>
 {:else if path==='/tickets'}<form on:submit|preventDefault={()=>run(()=>filter('/admin/v1/tickets',ticketQuery(status,category)))}><label>状態<input bind:value={status}></label><label>種別<input bind:value={category}></label><button disabled={pending}>絞り込み</button></form><section><h2>返信・状態変更・FAQ化</h2><TicketReply execute={()=>{}}/></section>
 {:else if path==='/notices'}<section><h2>作成・予約公開</h2><p>入力・応答形式確定待ち</p></section>
 {:else if path==='/security'}<form on:submit|preventDefault={()=>run(()=>filter('/admin/v1/security-events',securityQuery(severity)))}><label>重大度<input bind:value={severity}></label><button disabled={pending}>絞り込み</button></form><section><h2>検知イベント・一時制限</h2><p>イベントの処理・解除の入力形式確定待ち</p><button disabled>解除</button></section>
 {:else if path==='/audit'}<form on:submit|preventDefault={()=>run(()=>filter('/admin/v1/audit-logs',auditQuery({actor,action,from,to})))}><label>操作者<input bind:value={actor}></label><label>操作<input bind:value={action}></label><label>開始日時<input bind:value={from}></label><label>終了日時<input bind:value={to}></label><button disabled={pending}>検索</button></form><button on:click={()=>run(async()=>{await api('/admin/v1/audit-logs/verify');message='検査結果の応答形式確定待ち'})}>改ざん検査結果を取得</button>
 {:else if path==='/server-status'}<StatusPanel unavailable/>
 {:else if path==='/legal'}<section><h2>規約版の登録・公開・同意履歴</h2><p>入力・応答形式確定待ち</p></section>{/if}
{:else if path}<p>管理者セッションを確認しています。</p><a href="/admin/login">ログイン</a>{/if}
{#if dangerous}<TotpDialog title={dialogTitle} execute={dangerous} on:done={()=>dangerous=null} on:close={()=>dangerous=null} on:expired={expire}/>{/if}
