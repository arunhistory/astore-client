<script lang="ts">
 import {page} from '$app/stores';import {goto} from '$app/navigation';import {onMount} from 'svelte';
 import {api,json,ApiError,requestDeletion} from '$lib/api';import {detectOS,buttonState,validEmail,validName,validPassword,safeReturn} from '$lib/model';
 import type {Summary,Detail,User,Build,Session,LibraryItem} from '$lib/model';
 let path='',query=new URLSearchParams(),apps:Summary[]=[],detail:Detail|null=null,user:User|null=null,library:LibraryItem[]=[],sessions:Session[]=[],error='',message='',busy=false;
 let email='',password='',name='',terms=false,privacy=false,marketing=false,reauth='',newEmail='',newPassword='',q='',genre='',os='',price='',subject='',body='',category='other',number='';
 let preferred=detectOS(typeof navigator==='undefined'?'':navigator.userAgent);
 let mounted=false;let generation=0;let confirmDelete=false;let deletePending=false;let appSlug='';
 onMount(()=>{mounted=true;});
 $: if(mounted){void load($page.url.pathname,$page.url.search);}
 async function request<T>(url:string,init?:RequestInit){return api<T>(url,init,{onRetry:s=>message='混雑しています。'+s+'秒後に自動で再試行します'});}
 async function load(p:string,s:string){const seq=++generation;path=p;query=new URLSearchParams(s);error='';message='';detail=null;apps=[];library=[];sessions=[];confirmDelete=false;deletePending=false;reauth='';try{
 const me=await request<User>('/v1/me').catch(e=>{if(e instanceof ApiError&&e.status===401)return null;throw e;});if(seq!==generation)return;user=me;
 if(p==='/contact'){appSlug=query.get('app')??'';}
 if(p==='/'||p==='/apps'){q=query.get('q')??'';genre=query.get('genre')??'';os=query.get('os')??'';price=query.get('price')??'';const rows=await request<Summary[]>('/v1/apps?'+new URLSearchParams({q,genre,os,price}));if(seq===generation)apps=rows;}
 else if(p.startsWith('/apps/')){const d=await request<Detail>('/v1/apps/'+encodeURIComponent(p.split('/')[2]));if(seq===generation)detail=d;}
 else if(p==='/verify'){await request('/v1/auth/verify-email',json('POST',{token:query.get('token')}));message='メール確認が完了しました';}
 else if(p==='/library'||p==='/account'){if(!user){await goto('/login?return_to='+encodeURIComponent(p));return;}if(p==='/library'){const rows=await request<LibraryItem[]>('/v1/library');if(seq===generation)library=rows;}else{name=user.display_name;marketing=user.marketing_email;{const rows=await request<Session[]>('/v1/me/sessions');if(seq===generation)sessions=rows;}}}
 }catch(e){if(seq===generation)error=e instanceof Error?e.message:'通信エラー';}}
 async function run(fn:()=>Promise<void>){if(busy)return;busy=true;error='';message='';try{await fn();}catch(e){error=e instanceof Error?e.message:'通信エラー';}finally{busy=false;}}
 async function login(){try{await request('/v1/auth/login',json('POST',{email,password}));message='';await goto(safeReturn(query.get('return_to')));}finally{password='';}}
 async function signup(){if(!validEmail(email)||!validName(name)||!validPassword(password)||!terms||!privacy){error='入力内容を確認してください';return;}/* TODO: 規約IDの応答形式確定後に送信 */message='規約IDのAPI仕様確定待ちです';}
 async function acquire(platform:string){if(!detail)return;if(!user){await goto('/login?return_to='+encodeURIComponent(path));return;}if(!user.email_verified)throw Error('メールアドレスの確認が必要です');const product=detail.products.find(p=>p.price_jpy===0&&p.platforms.includes(platform));if(!product)throw Error('対象の無料商品がありません');await request('/v1/acquire',json('POST',{product_id:product.id}));detail=await request<Detail>('/v1/apps/'+detail.slug);}
 function state(b:Build){const product=detail?.products.find(p=>p.platforms.includes(b.platform));return buttonState({loggedIn:!!user,owned:!!product?.owned,free:product?.price_jpy===0,available:b.available,supported:true});}
 async function reauthenticate(){const pw=reauth;reauth='';if(!pw)throw Error('再認証パスワードを入力してください');await request('/v1/auth/reauth',json('POST',{password:pw}));}
 async function reserveDeletion(){if(!confirmDelete||!user?.has_password)return;const pw=reauth;reauth='';confirmDelete=false;await requestDeletion(pw);deletePending=true;message='アカウント削除を予約しました。30日以内のログインで取り消せます。';/* TODO: API仕様に取消期限のJSONフィールドが確定したら表示する */}
 async function cancelDeletion(){await request('/v1/me/delete/cancel',json('POST'));deletePending=false;message='削除予約を取り消しました';}
 async function unlink(provider:string){if(!user||!user.identities.includes(provider)||(!user.has_password&&user.identities.length<=1))return;await reauthenticate();await request('/v1/me/identities/'+encodeURIComponent(provider),json('DELETE'));user=await request<User>('/v1/me');message='連携を解除しました';}
 async function suggest(){if(!subject.trim()||!body.trim()||[...body].length>4000)throw Error('件名と本文を確認してください');await request('/v1/support/suggest',json('POST',{subject,body,...(appSlug?{app_slug:appSlug}:{})}));/* TODO: FAQ候補の応答形式確定後に候補を提示し、未解決の場合のみ送信 */message='FAQ候補の表示形式確定待ちです';}

</script>
<svelte:head><title>A Store</title></svelte:head>
{#if message}<p role="status">{message}</p>{/if}{#if error}<p class="error" role="alert">{error}</p>{/if}
{#if path==='/'||path==='/apps'}
 <h1>{path==='/'?'A Store':'アプリ一覧'}</h1>
 {#if path==='/'}<h2>新着アプリ</h2><p><a href="/notices">お知らせを見る</a></p>{/if}
 <form on:submit|preventDefault={()=>goto('/apps?'+new URLSearchParams({q,genre,os,price}))}><label>キーワード<input bind:value={q}></label><label>ジャンル<input bind:value={genre}></label><label>OS<select bind:value={os}><option value="">すべて</option><option value="android">Android</option><option value="windows">Windows</option></select></label><label>価格<select bind:value={price}><option value="">すべて</option><option value="free">無料</option><option value="paid">有料</option></select></label><button>検索</button></form>
 <div class="cards">{#each apps as app}<article>{#if app.icon_url}<img src={app.icon_url} alt={app.name+'のアイコン'}>{/if}<h2><a href={'/apps/'+app.slug}>{app.name}</a></h2><p>{app.summary}</p><p>{app.genre} · {app.platforms.join(' / ')} · {app.is_free?'無料':'¥'+app.price_from_jpy}</p></article>{/each}</div>
{:else if detail}
 <h1>{detail.name}</h1><p>{detail.summary}</p><p>{detail.genre}</p>
 {#if !detail.builds.some(b=>b.platform===preferred)}<p>この OS には未対応</p>{/if}
 {#each [...detail.builds].sort((a,b)=>Number(b.platform===preferred)-Number(a.platform===preferred)) as build}
 <article><h2>{build.platform}</h2><p>バージョン {build.version_name} · {build.size_bytes} bytes</p><p>動作環境 {build.min_os} / 更新日 {build.updated_at}</p><p>必要な権限 {build.permissions.join('、')}</p><p>SHA-256: {build.sha256}</p>
 {#if state(build)==='login'||state(build)==='acquire'}<button disabled={busy} on:click={()=>run(()=>acquire(build.platform))}>入手する</button>
 {:else if state(build)==='download'}<button disabled>ダウンロード（{build.platform}）</button><p>ダウンロードIDのAPI仕様確定待ち</p>
 {:else if state(build)==='halted'}<button disabled>現在配信を停止しています</button>{:else}<button disabled>購入機能は後日対応</button>{/if}
 {#if build.platform==='android'}<details><summary>Android インストール手順</summary><p>信頼できる配布元であることを確認し、必要な場合だけブラウザに「不明なアプリのインストール」を許可してください。終了後は許可を解除してください。</p></details>{:else if build.platform==='windows'}<details><summary>Windows SmartScreen</summary><p>配布元と SHA-256 を確認してください。信頼できる場合のみ「詳細情報」から実行を選択できます。</p></details>{/if}
 </article>{/each}
{:else if path==='/login'}
 <h1>ログイン</h1><form on:submit|preventDefault={()=>run(login)}><label>メール<input type="email" bind:value={email} required></label><label>パスワード<input type="password" bind:value={password} required></label><button disabled={busy}>ログイン</button></form><a href={'/v1/auth/google/start?return_to='+encodeURIComponent(safeReturn(query.get('return_to')))}>Google でログイン</a><p><a href="/signup">新規登録</a> / <a href="/reset">パスワード再設定</a></p>
{:else if path==='/signup'}
 <h1>新規登録</h1><form on:submit|preventDefault={()=>run(signup)}><label>メール<input type="email" bind:value={email} required></label><label>表示名<input bind:value={name} required></label><label>パスワード<input type="password" bind:value={password} required></label><label><input type="checkbox" bind:checked={terms}>利用規約に同意</label><label><input type="checkbox" bind:checked={privacy}>プライバシーポリシーに同意</label><button disabled={busy}>登録する</button></form>
{:else if path==='/verify'}<h1>メール確認</h1><a href="/login">ログインへ</a>
{:else if path==='/reset'||path==='/reset/confirm'}
 <h1>パスワード再設定</h1><form on:submit|preventDefault={()=>run(async()=>{if(path==='/reset'){await request('/v1/auth/password-reset/request',json('POST',{email}));message='再設定の案内を送信しました';}else{if(!validPassword(password))throw Error('パスワードは10〜128文字です');await request('/v1/auth/password-reset/confirm',json('POST',{token:query.get('token'),password}));message='再設定しました';}})}>{#if path==='/reset'}<label>メール<input type="email" bind:value={email} required></label>{:else}<label>新しいパスワード<input type="password" bind:value={password} required></label>{/if}<button disabled={busy}>送信</button></form>
{:else if path==='/library'}
 <h1>ライブラリ</h1>{#each library as row}<article><a href={'/apps/'+row.app.slug}>{row.app.name}</a><p>取得日 {row.acquired_at}</p>{#each row.builds as b}<p>{b.platform} {b.version_name} <button disabled>ダウンロード</button></p>{/each}</article>{:else}<p>取得済みアプリがありません</p>{/each}
{:else if path==='/account'&&user}
 <h1>アカウント設定</h1><p>{user.email} / {user.email_verified?'確認済み':'未確認'}</p>{#if !user.email_verified}<button on:click={()=>run(async()=>{await request('/v1/auth/resend-verification',json('POST'));message='確認メールを再送しました';})}>確認メール再送</button>{/if}
 <form on:submit|preventDefault={()=>run(async()=>{if(!validName(name))throw Error('表示名を確認してください');await request('/v1/me',json('PATCH',{display_name:name,marketing_email:marketing}));message='保存しました';})}><label>表示名<input bind:value={name}></label><label><input type="checkbox" bind:checked={marketing}>宣伝メールを受け取る</label><button>保存</button></form>
 <section><h2>端末・セッション</h2>{#each sessions as session}<p>{session.device_label} {session.country} {session.last_seen_at} {session.current?'現在の端末':''}<button on:click={()=>run(async()=>{await request('/v1/me/sessions/'+encodeURIComponent(session.id),json('DELETE'));sessions=await request<Session[]>('/v1/me/sessions');})}>ログアウト</button></p>{/each}<button on:click={()=>run(async()=>{await request('/v1/me/sessions/revoke-others',json('POST'));sessions=await request<Session[]>('/v1/me/sessions');})}>他のすべてからログアウト</button></section>
 <section><h2>重要操作</h2><label>再認証パスワード<input type="password" bind:value={reauth}></label><label>新メール<input type="email" bind:value={newEmail}></label><button on:click={()=>run(async()=>{if(!validEmail(newEmail))throw Error('メールアドレスを確認してください');await reauthenticate();await request('/v1/me/email',json('POST',{new_email:newEmail}));message='確認メールを送信しました';})}>メール変更</button><label>新パスワード<input type="password" bind:value={newPassword}></label><button on:click={()=>run(async()=>{if(!validPassword(newPassword))throw Error('パスワードは10〜128文字です');await reauthenticate();await request('/v1/me/password',json('POST',{new_password:newPassword}));newPassword='';message='変更しました';})}>パスワード変更</button><h3>アカウント削除</h3><p>削除予約から30日間は取り消せます。猶予期間中にログインすると取消になります。</p>{#if user.has_password}{#if !deletePending}<label><input type="checkbox" bind:checked={confirmDelete}>削除予約の内容を確認しました</label><button disabled={busy||!confirmDelete||!reauth} on:click={()=>run(reserveDeletion)}>削除を予約する</button>{:else}<button disabled={busy} on:click={()=>run(cancelDeletion)}>削除予約を取り消す</button>{/if}{:else}<p>Google再認証の契約確定待ちです。</p>{/if}
 <h3>外部アカウント連携</h3>{#each user.identities as provider}<p>{provider} <button disabled={busy||!user.has_password||!reauth||(!user.has_password&&user.identities.length<=1)} on:click={()=>run(()=>unlink(provider))}>連携解除</button></p>{/each}{#if !user.identities.includes('google')}<p>Google連携追加：再認証・302遷移の仕様確定待ち</p>{/if}</section>
 <button disabled={busy} on:click={()=>run(async()=>{await request('/v1/auth/logout',json('POST'));await goto('/');})}>ログアウト</button>
{:else if path.startsWith('/notices')}<h1>お知らせ</h1><p>一覧・詳細の応答形式確定待ち</p>
{:else if path.startsWith('/help')}<h1>FAQ・ヘルプ</h1><p>FAQの応答形式確定待ち</p><a href="/contact">お問い合わせ</a>
{:else if path.startsWith('/legal/')}<h1>規約</h1><p>規約本文・版・IDの応答形式確定待ち</p>
{:else if path==='/contact'}
 <h1>お問い合わせ</h1><form on:submit|preventDefault={()=>run(suggest)}><label>種別<select bind:value={category}><option value="other">その他</option><option value="bug">不具合報告</option><option value="request">機能要望</option><option value="report">通報</option><option value="account">アカウント</option></select></label>{#if !user}<label>メール<input type="email" bind:value={email} required></label>{/if}<label>対象アプリ（任意）<input bind:value={appSlug}></label><label>件名<input bind:value={subject} required></label><label>本文<textarea bind:value={body} maxlength="4000" required></textarea></label><button disabled={busy}>FAQ候補を確認</button></form><form on:submit|preventDefault={()=>run(async()=>{await request('/v1/support/tickets/'+encodeURIComponent(number)+'/messages',json('POST',{body}));message='追記しました';})}><label>チケット番号<input bind:value={number} required></label><button disabled={!user}>追記</button></form>
{:else if path}<h1>ページがありません</h1>{/if}