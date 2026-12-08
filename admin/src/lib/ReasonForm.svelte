<script lang="ts">
 import {validReason} from './model';
 export let action:'grant'|'revoke';export let enabled=false;export let pending=false;export let execute:(reason:string)=>void;
 let reason='';const label=action==='grant'?'権利付与':'権利停止';
 function submit(){if(!enabled||pending||!validReason(reason))return;execute(reason.trim());reason=''}
</script>
<form on:submit|preventDefault={submit}><h3>{label}</h3><label>理由<textarea bind:value={reason} required></textarea></label><button disabled={!enabled||pending||!validReason(reason)}>{label}</button>{#if !validReason(reason)}<p>理由が必要です。</p>{/if}{#if !enabled}<p>対象とAPI入力形式の確定待ち</p>{/if}</form>