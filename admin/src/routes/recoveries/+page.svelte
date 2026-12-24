<script lang="ts">
  import { timeLabel } from '$lib/format';
  import { recoveryStatusLabel } from '$lib/recovery';
  import type { PageData } from './$types';
  export let data: PageData;
  const tabs = ['pending', 'approved', 'done', 'rejected', 'cancelled', 'expired', ''];
</script>

<h1>アカウント復旧の申請</h1>
<p>メールアドレスを変える復旧の申請です。本人の確認がそろったものだけ承認できます。</p>
<nav class="chip-row">
  {#each tabs as tab (tab)}
    <a
      href={'/admin/recoveries?status=' + tab}
      aria-current={data.status === tab ? 'page' : undefined}>{recoveryStatusLabel(tab)}</a
    >
  {/each}
</nav>
{#each data.items as row (row.id)}
  <article class="surface-card">
    <h2><a href={'/admin/recoveries/' + row.id}>{timeLabel(row.created_at)}の申請</a></h2>
    <p>
      {recoveryStatusLabel(row.status)} / 新しいメール：{row.new_email ?? '—'} / {row.approvable
        ? '承認できる'
        : '確認が足りない'}
    </p>
  </article>
{:else}<p>申請はありません</p>{/each}
