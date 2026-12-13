<script lang="ts">
  import { genders, todayJst, needsGuardian } from './profile';
  import type { ProfileInput } from './types';
  export let profile: ProfileInput;
  export let disabled = false;
  let year = '';
  let month = '';
  let day = '';
  const thisYear = Number(todayJst().slice(0, 4));
  const years = Array.from({ length: Math.min(122, thisYear - 1899) }, (_, i) =>
    String(thisYear - i),
  );
  const months = Array.from({ length: 12 }, (_, i) => String(i + 1).padStart(2, '0'));
  $: days = Array.from(
    {
      length: year && month ? new Date(Date.UTC(Number(year), Number(month), 0)).getUTCDate() : 31,
    },
    (_, i) => String(i + 1).padStart(2, '0'),
  );
  $: if (day && !days.includes(day)) day = '';
  $: birthDate = year && month && day ? year + '-' + month + '-' + day : '';
  $: underage = needsGuardian(birthDate);
  $: if (profile.birth_date !== birthDate || (!underage && profile.guardian_consent)) {
    profile = {
      ...profile,
      birth_date: birthDate,
      guardian_consent: underage && profile.guardian_consent,
    };
  }
</script>

<fieldset {disabled}>
  <legend>生年月日（登録後は変更できません）</legend>
  <label
    >年<select aria-label="生年" bind:value={year} required
      ><option value="">選択</option>{#each years as value (value)}<option {value}>{value}年</option
        >{/each}</select
    ></label
  >
  <label
    >月<select aria-label="生月" bind:value={month} required
      ><option value="">選択</option>{#each months as value (value)}<option {value}
          >{Number(value)}月</option
        >{/each}</select
    ></label
  >
  <label
    >日<select aria-label="生日" bind:value={day} required
      ><option value="">選択</option>{#each days as value (value)}<option {value}
          >{Number(value)}日</option
        >{/each}</select
    ></label
  >
  <label
    >性別<select aria-label="性別" bind:value={profile.gender} required
      ><option value="">選択</option>{#each genders as g (g.value)}<option value={g.value}
          >{g.label}</option
        >{/each}</select
    ></label
  >
  {#if underage}<label
      ><input
        type="checkbox"
        bind:checked={profile.guardian_consent}
        required
      />保護者の同意を得ています</label
    >{/if}
</fieldset>
