<script lang="ts">
 export let enabled=false;export let pending=false;export let execute:(body:string)=>void;
 let body='';
 function submit(){if(!enabled||pending||!body.trim())return;execute(body.trim());}
</script><form on:submit|preventDefault={submit}><h3>返信</h3><label>返信本文<textarea bind:value={body} required></textarea></label><button disabled={!enabled||pending||!body.trim()}>返信</button>{#if !enabled}<p>チケット選択と返信API入力形式の確定待ち</p>{/if}</form>