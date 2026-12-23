<script lang="ts">
  import { goto, invalidateAll } from '$app/navigation';
  import { request, errorMessage } from '$lib/session';
  import { segment } from '$lib/api';
  import {
    editableGameFields,
    KEY_PATTERN,
    type Achievement,
    type Leaderboard,
    type LeaderboardEntry,
  } from '$lib/wp30';
  import type { PageData } from './$types';
  export let data: PageData;
  let busy = false;
  let error = '';
  let message = '';
  type AchForm = Omit<Achievement, 'id' | 'sort' | 'unlocked_count'> & { id: string };
  type BoardForm = Omit<Leaderboard, 'id' | 'score_count'> & { id: string };
  let ach: AchForm | null = null;
  let board: BoardForm | null = null;
  let top: { board: Leaderboard; items: LeaderboardEntry[] } | null = null;

  function choose(appId: string, tab = data.tab) {
    goto('/admin/games?' + new URLSearchParams({ app_id: appId, tab }).toString());
  }
  async function run(work: () => Promise<unknown>, done = '保存しました') {
    if (busy) return;
    busy = true;
    error = '';
    message = '';
    try {
      await work();
      message = done;
      await invalidateAll();
    } catch (e) {
      error = errorMessage(e);
    } finally {
      busy = false;
    }
  }
  const appPath = () => '/admin/v1/apps/' + segment(data.appId);
  function newAchievement() {
    ach = { id: '', key: '', name: '', description: '', points: 10, hidden: false };
  }
  function saveAchievement() {
    const form = ach;
    if (!form) return;
    const body = form.id
      ? { name: form.name, description: form.description, points: form.points, hidden: form.hidden }
      : form;
    run(async () => {
      await (form.id
        ? request('/admin/v1/achievements/' + segment(form.id), 'PATCH', body)
        : request(appPath() + '/achievements', 'POST', body));
      ach = null;
    });
  }
  function deleteAchievement(a: Achievement) {
    const text =
      a.unlocked_count > 0
        ? a.unlocked_count + ' 人の記録も消えます。消しますか？'
        : '「' + a.name + '」を消しますか？';
    if (!confirm(text)) return;
    run(() => request('/admin/v1/achievements/' + segment(a.id), 'DELETE'), '消しました');
  }
  function move(index: number, delta: number) {
    const ids = data.achievements.map((a) => a.id);
    const to = index + delta;
    if (to < 0 || to >= ids.length) return;
    [ids[index], ids[to]] = [ids[to], ids[index]];
    run(() => request(appPath() + '/achievements/order', 'PUT', { ids }), '並べ替えました');
  }
  function newBoard() {
    board = {
      id: '',
      key: '',
      name: '',
      sort_order: 'desc',
      min_score: 0,
      max_score: 999999999,
      format: 'number',
    };
  }
  function saveBoard() {
    const form = board;
    if (!form) return;
    const body = form.id
      ? {
          name: form.name,
          min_score: form.min_score,
          max_score: form.max_score,
          format: form.format,
        }
      : form;
    run(async () => {
      await (form.id
        ? request('/admin/v1/leaderboards/' + segment(form.id), 'PATCH', body)
        : request(appPath() + '/leaderboards', 'POST', body));
      board = null;
    });
  }
  function deleteBoard(b: Leaderboard) {
    const text =
      b.score_count > 0
        ? b.score_count + ' 人の記録も消えます。消しますか？'
        : '「' + b.name + '」を消しますか？';
    if (!confirm(text)) return;
    run(() => request('/admin/v1/leaderboards/' + segment(b.id), 'DELETE'), '消しました');
  }
  async function showTop(b: Leaderboard) {
    error = '';
    try {
      const result = await request<{ items: LeaderboardEntry[] }>(
        '/admin/v1/leaderboards/' + segment(b.id) + '/top',
      );
      top = { board: b, items: result.items };
    } catch (e) {
      error = errorMessage(e);
    }
  }
  function deleteScore(entry: LeaderboardEntry) {
    const current = top;
    if (
      !current ||
      !confirm(entry.display_name + ' のスコアを消しますか？（TOTP の確認があります）')
    )
      return;
    run(async () => {
      await request(
        '/admin/v1/leaderboards/' + segment(current.board.id) + '/scores/' + segment(entry.user_id),
        'DELETE',
      );
      await showTop(current.board);
    }, 'スコアを消しました');
  }
  $: achFields = editableGameFields('achievement', !!ach?.id);
  $: boardFields = editableGameFields('leaderboard', !!board?.id);
</script>

<h1>ゲーム用サービス</h1>
<label
  >製品
  <select value={data.appId} on:change={(e) => choose(e.currentTarget.value)}>
    {#each data.apps as app (app.id)}<option value={app.id}>{app.name}</option>{/each}
  </select>
</label>
<nav class="tabs" aria-label="ゲーム用サービス">
  <button
    aria-pressed={data.tab === 'achievements'}
    on:click={() => choose(data.appId, 'achievements')}>実績</button
  >
  <button
    aria-pressed={data.tab === 'leaderboards'}
    on:click={() => choose(data.appId, 'leaderboards')}>ランキング</button
  >
</nav>
{#if error}<p role="alert">{error}</p>{/if}
{#if message}<p role="status">{message}</p>{/if}

{#if data.tab === 'achievements'}
  <button disabled={busy || !data.appId} on:click={newAchievement}>実績を追加</button>
  {#if ach}
    <form class="card" on:submit|preventDefault={saveAchievement}>
      <label
        >key（英小文字・数字・_。作ったら変えられません）
        <input
          bind:value={ach.key}
          readonly={!achFields.includes('key')}
          maxlength="40"
          name="key"
        />
      </label>
      <label>名前<input bind:value={ach.name} maxlength="40" required /></label>
      <label>説明<textarea bind:value={ach.description} maxlength="200"></textarea></label>
      <label>ポイント<input type="number" min="0" max="1000" bind:value={ach.points} /></label>
      <label><input type="checkbox" bind:checked={ach.hidden} /> 解除するまで隠す</label>
      <button disabled={busy || ach.name.trim() === '' || (!ach.id && !KEY_PATTERN.test(ach.key))}
        >保存</button
      >
      <button type="button" on:click={() => (ach = null)}>やめる</button>
    </form>
  {/if}
  <table>
    <thead><tr><th>key</th><th>名前</th><th>ポイント</th><th>解除</th><th></th></tr></thead>
    <tbody>
      {#each data.achievements as a, i (a.id)}
        <tr>
          <td><code>{a.key}</code></td>
          <td>{a.name}{a.hidden ? '（隠し）' : ''}</td>
          <td>{a.points}</td>
          <td>{a.unlocked_count} 人</td>
          <td>
            <button disabled={busy || i === 0} aria-label="上へ" on:click={() => move(i, -1)}
              >↑</button
            >
            <button
              disabled={busy || i === data.achievements.length - 1}
              aria-label="下へ"
              on:click={() => move(i, 1)}>↓</button
            >
            <button disabled={busy} on:click={() => (ach = { ...a })}>編集</button>
            <button disabled={busy} on:click={() => deleteAchievement(a)}>削除</button>
          </td>
        </tr>
      {/each}
    </tbody>
  </table>
{:else}
  <button disabled={busy || !data.appId} on:click={newBoard}>ランキングを追加</button>
  {#if board}
    <form class="card" on:submit|preventDefault={saveBoard}>
      <label
        >key（作ったら変えられません）
        <input bind:value={board.key} readonly={!boardFields.includes('key')} maxlength="40" />
      </label>
      <label>名前<input bind:value={board.name} maxlength="40" required /></label>
      <label
        >並べ方（作ったら変えられません）
        <select bind:value={board.sort_order} disabled={!boardFields.includes('sort_order')}>
          <option value="desc">大きいほど上</option>
          <option value="asc">小さいほど上</option>
        </select>
      </label>
      <label>最小<input type="number" bind:value={board.min_score} /></label>
      <label>最大<input type="number" bind:value={board.max_score} /></label>
      <label
        >表示
        <select bind:value={board.format}>
          <option value="number">数</option>
          <option value="time_ms">時間（ミリ秒）</option>
        </select>
      </label>
      <button
        disabled={busy ||
          board.name.trim() === '' ||
          board.min_score > board.max_score ||
          (!board.id && !KEY_PATTERN.test(board.key))}>保存</button
      >
      <button type="button" on:click={() => (board = null)}>やめる</button>
    </form>
  {/if}
  <table>
    <thead><tr><th>key</th><th>名前</th><th>並べ方</th><th>件数</th><th></th></tr></thead>
    <tbody>
      {#each data.leaderboards as b (b.id)}
        <tr>
          <td><code>{b.key}</code></td>
          <td>{b.name}</td>
          <td>{b.sort_order === 'desc' ? '大きいほど上' : '小さいほど上'}</td>
          <td>{b.score_count}</td>
          <td>
            <button disabled={busy} on:click={() => showTop(b)}>上位 100</button>
            <button disabled={busy} on:click={() => (board = { ...b })}>編集</button>
            <button disabled={busy} on:click={() => deleteBoard(b)}>削除</button>
          </td>
        </tr>
      {/each}
    </tbody>
  </table>
  {#if top}
    <section class="card">
      <h2>{top.board.name} の上位</h2>
      <ol>
        {#each top.items as entry (entry.user_id)}
          <li>
            {entry.display_name}：{entry.score}{entry.status === 'pending' ? '（確認待ち）' : ''}
            <button disabled={busy} on:click={() => deleteScore(entry)}>スコアを消す</button>
          </li>
        {/each}
      </ol>
    </section>
  {/if}
{/if}

<style>
  label {
    display: block;
    margin: 8px 0;
  }
  .tabs {
    display: flex;
    gap: 8px;
    margin: 12px 0;
  }
  button[aria-pressed='true'] {
    font-weight: bold;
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
