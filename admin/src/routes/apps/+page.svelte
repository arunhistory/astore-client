<script lang="ts">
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
    if (busy || !validSlug(slug)) return;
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
    <p>{app.slug} / {app.status}</p>
    <a href={'/admin/apps/' + app.id + '/releases'}>リリース管理</a>
  </article>{/each}
<form on:submit|preventDefault={create}>
  <h2>アプリ登録</h2>
  <label>Slug<input bind:value={slug} required pattern={slugPattern} /></label>
  <label>アプリ名<input bind:value={name} required /></label>
  <label>ジャンル<input bind:value={genre} required /></label>
  <button disabled={busy || !validSlug(slug)}>登録</button>
</form>
