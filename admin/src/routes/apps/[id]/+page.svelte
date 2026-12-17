<script lang="ts">
  import { label, devRegistrationValues } from '$lib/labels';
  import { genres, validGenre } from '$lib/genres';
  import { ageLabel, osLabel } from '$lib/format';
  import { request, errorMessage } from '$lib/session';
  import AppMedia from '$lib/AppMedia.svelte';
  import type { AdminApp, AdminAppInput, Platform } from '$lib/types';
  import type { PageData } from './$types';
  export let data: PageData;
  let app: AdminApp = { ...data.result, dev_registration: data.result.dev_registration ?? 'none' };
  const originalRepo = data.result.github_repo;
  let certPlatform: Platform = 'android';
  let certHash = '';
  let certNote = '';
  let busy = false;
  let error = '';
  let message = '';
  async function send(path: string, method: string, body: unknown) {
    if (busy) return;
    busy = true;
    error = '';
    message = '';
    try {
      app = await request<AdminApp>('/admin/v1/apps/' + app.id + path, method, body);
      message = '保存しました';
    } catch (e) {
      error = errorMessage(e);
    } finally {
      busy = false;
    }
  }
  function save() {
    if (!validGenre(app.genre)) return;
    const input: AdminAppInput = {
      slug: app.slug,
      name: app.name,
      summary: app.summary,
      description_md: app.description_md,
      genre: app.genre,
      age_rating: app.age_rating,
      status: app.status,
      dev_registration: app.dev_registration ?? 'none',
      github_repo: app.github_repo || null,
      auto_import: app.auto_import,
      android_package: app.android_package || null,
      featured_rank: app.featured_rank,
      min_supported: app.min_supported,
    };
    return send('', 'PATCH', input);
  }
  function addCert() {
    if (!/^[0-9a-f]{64}$/.test(certHash)) return;
    return send('/signing-certs', 'PUT', {
      items: [
        ...app.signing_certs,
        { platform: certPlatform, cert_sha256: certHash, ...(certNote ? { note: certNote } : {}) },
      ],
    });
  }
</script>

<h1>アプリ編集：{app.name}</h1>
<a href={'/admin/apps/' + app.id + '/releases'}>リリース管理</a>
{#if error}<p role="alert">{error}</p>{/if}
{#if message}<p role="status">{message}</p>{/if}
<form on:submit|preventDefault={save}>
  <label>Slug<input bind:value={app.slug} required /></label>
  <label>アプリ名<input bind:value={app.name} required /></label>
  <label>概要<textarea bind:value={app.summary}></textarea></label>
  <label>詳細Markdown<textarea bind:value={app.description_md}></textarea></label>
  <label>
    ジャンル<select bind:value={app.genre} required>
      <option value="" disabled>選択してください</option>
      {#each genres as item (item.id)}
        <option value={item.id}>{item.name}</option>
      {/each}
    </select>
  </label>
  <label
    >年齢区分<select bind:value={app.age_rating}
      >{#each ['all', '12', '15', '18'] as age (age)}
        <option value={age}>{ageLabel(age)}</option>{/each}</select
    ></label
  >
  <label
    >公開状態<select bind:value={app.status}
      >{#each ['draft', 'published', 'hidden'] as status (status)}
        <option value={status}>{label(status)}</option>{/each}</select
    ></label
  >
  <label
    >GitHubリポジトリ
    <select bind:value={app.github_repo}>
      <option value={null}>未選択</option>
      {#if originalRepo && !data.github.repos.some((r) => r.full_name === originalRepo)}
        <option value={originalRepo} disabled>{originalRepo}（未導入）</option>
      {/if}
      {#each data.github.repos as repo (repo.full_name)}
        <option value={repo.full_name}>{repo.full_name}</option>
      {/each}
    </select>
  </label>
  <label><input type="checkbox" bind:checked={app.auto_import} />自動取込</label>
  <label>Google の開発者登録<select bind:value={app.dev_registration}>
    {#each devRegistrationValues as value (value)}<option {value}>{label(value)}</option>{/each}
  </select></label>
  <label>Androidパッケージ<input bind:value={app.android_package} /></label>
  <label>特集順位<input type="number" bind:value={app.featured_rank} /></label>
  <label
    >Android 最低対応版コード<input
      type="number"
      min="1"
      bind:value={app.min_supported.android}
    /></label
  >
  <label
    >Windows 最低対応版コード<input
      type="number"
      min="1"
      bind:value={app.min_supported.windows}
    /></label
  >
  <button disabled={busy || !validGenre(app.genre)}>保存</button>
</form>
<AppMedia bind:app />
<section>
  <h2>署名証明書</h2>
  {#each app.signing_certs as cert, i (cert.platform + ':' + cert.cert_sha256)}<p>
      {osLabel(cert.platform)} / {cert.cert_sha256} / {cert.note ?? ''}
    </p>
    <button
      disabled={busy}
      on:click={() =>
        send('/signing-certs', 'PUT', {
          items: app.signing_certs
            .filter((_, j) => i !== j)
            .map(({ platform, cert_sha256, note }) => ({
              platform,
              cert_sha256,
              ...(note ? { note } : {}),
            })),
        })}>削除</button
    >{/each}
  <label
    >OS<select bind:value={certPlatform}
      ><option value="android">Android</option><option value="windows">Windows</option></select
    ></label
  >
  <label>SHA-256<input bind:value={certHash} /></label>
  <label>備考<input bind:value={certNote} /></label>
  <button disabled={busy || !/^[0-9a-f]{64}$/.test(certHash)} on:click={addCert}>証明書登録</button>
</section>
