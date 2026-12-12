<script lang="ts">
  import { label } from '$lib/labels';
  import { genres, validGenre } from '$lib/genres';
  import { slugPattern, validSlug } from '$lib/model';
  import { goto } from '$app/navigation';
  import { request, errorMessage } from '$lib/session';
  import type { AdminApp } from '$lib/types';
  import type { PageData } from './$types';
  export let data: PageData;
  let slug = '';
  let name = '';
  let genre = '';
  let error = '';
  let busy = false;
  async function create() {
    if (busy || !validSlug(slug) || !validGenre(genre)) return;
    busy = true;
    try {
      const app = await request<AdminApp>('/admin/v1/apps', 'POST', { slug, name, genre });
      await goto('/admin/apps/' + app.id);
    } catch (e) {
      error = errorMessage(e);
    } finally {
      busy = false;
    }
  }
</script>

<h1>アプリ一覧・編集</h1>
{#if error}<p role="alert">{error}</p>{/if}
{#each data.result.items as app (app.id)}<article>
    <h2><a href={'/admin/apps/' + app.id}>{app.name}</a></h2>
    <p>{app.slug} / {label(app.status)}</p>
    <small>Google の開発者登録：{label(app.dev_registration ?? 'none')}</small>
    {#if app.is_store}<p>ストアアプリ</p>{/if}
    <a href={'/admin/apps/' + app.id + '/releases'}>リリース管理</a>
  </article>{/each}
<form on:submit|preventDefault={create}>
  <h2>アプリ登録</h2>
  <label>Slug<input bind:value={slug} required pattern={slugPattern} /></label>
  <label>アプリ名<input bind:value={name} required /></label>
  <label>
    ジャンル<select bind:value={genre} required>
      <option value="" disabled>選択してください</option>
      {#each genres as item (item.id)}
        <option value={item.id}>{item.name}</option>
      {/each}
    </select>
  </label>
  <button disabled={busy || !validSlug(slug) || !validGenre(genre)}>登録</button>
</form>
