<script lang="ts">
  import { invalidateAll } from '$app/navigation';
  import { request, errorMessage } from '$lib/session';
  import { ngWordProblem, NG_WORD_LIMIT, type NgWord } from '$lib/wp30';
  import type { PageData } from './$types';
  export let data: PageData;
  let word = '';
  let severity: NgWord['severity'] = 'light';
  let busy = false;
  let error = '';
  $: problem = word === '' ? '' : ngWordProblem(word, data.items);

  async function add() {
    if (busy || ngWordProblem(word, data.items)) return;
    busy = true;
    error = '';
    try {
      await request('/admin/v1/ng-words', 'POST', { word: word.trim(), severity });
      word = '';
      await invalidateAll();
    } catch (e) {
      error = errorMessage(e);
    } finally {
      busy = false;
    }
  }
  async function remove(item: NgWord) {
    if (busy || !confirm('「' + item.word + '」を消しますか？（TOTP の確認があります）')) return;
    busy = true;
    error = '';
    try {
      await request('/admin/v1/ng-words/' + encodeURIComponent(item.word), 'DELETE');
      await invalidateAll();
    } catch (e) {
      error = errorMessage(e);
    } finally {
      busy = false;
    }
  }
</script>

<h1>NG ワード</h1>
<p><a href="/admin/reviews">レビューへ戻る</a></p>
<p>
  本文は正規化してから、ひらがな・カタカナ・全角半角・大文字小文字の違いを無視して部分一致で照らします。
  変えると全部のレビューの点数を計算し直します。{data.items.length} / {NG_WORD_LIMIT} 語。
</p>
{#if error}<p role="alert">{error}</p>{/if}
<form class="card" on:submit|preventDefault={add}>
  <label>語（1〜40 文字）<input bind:value={word} maxlength="40" /></label>
  <label
    >重さ
    <select bind:value={severity}>
      <option value="light">軽い</option>
      <option value="heavy">重い</option>
    </select>
  </label>
  {#if problem}<p class="field-error">{problem}</p>{/if}
  <button disabled={busy || word.trim() === '' || problem !== ''}>追加</button>
</form>
<table>
  <thead><tr><th>語</th><th>重さ</th><th></th></tr></thead>
  <tbody>
    {#each data.items as item (item.word)}
      <tr>
        <td>{item.word}</td>
        <td>{item.severity === 'heavy' ? '重い' : '軽い'}</td>
        <td><button disabled={busy} on:click={() => remove(item)}>削除</button></td>
      </tr>
    {/each}
  </tbody>
</table>

<style>
  label {
    display: block;
    margin: 8px 0;
  }
  table {
    width: 100%;
    border-collapse: collapse;
  }
  td,
  th {
    text-align: left;
    padding: 6px;
    border-bottom: 1px solid var(--c-line);
  }
</style>
