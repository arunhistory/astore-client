<script lang="ts">
  import { timeLabel } from '$lib/format';
  import { json } from '$lib/api';
  import { request, errorMessage } from '$lib/session';
  import type { TicketView } from '$lib/types';
  import type { PageData } from './$types';
  export let data: PageData;
  let update: { source: PageData; value: TicketView } | null = null;
  $: ticket = update?.source === data ? update.value : data.ticket;
  let body = '';
  let error = '';
  let busy = false;
  async function send() {
    if (busy) return;
    busy = true;
    const source = data;
    try {
      const value = await request<TicketView>(
        '/v1/support/tickets/' + ticket.number + '/messages',
        json('POST', {
          body,
          ...(data.key ? { key: data.key } : {}),
        }),
      );
      if (source === data) {
        update = { source, value };
        body = '';
      }
    } catch (e) {
      error = errorMessage(e);
    } finally {
      busy = false;
    }
  }
</script>

<h1>チケット {ticket.number}</h1>
<h2>{ticket.subject}</h2>
<p>{ticket.status}</p>
{#each ticket.messages as message, i (i)}
  <article>
    <p>{message.author} / {timeLabel(message.created_at)}</p>
    <p>{message.body}</p>
  </article>
{/each}
{#if error}<p role="alert">{error}</p>{/if}
{#if ticket.status !== 'closed' && ticket.status !== 'resolved'}
  <form on:submit|preventDefault={send}>
    <label>追記<textarea bind:value={body} required maxlength="4000"></textarea></label>
    <button disabled={busy}>追記する</button>
  </form>
{/if}
