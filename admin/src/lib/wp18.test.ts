import { it, expect } from 'vitest';
import { countLabel } from './demographics';
it('WP18W08 nullはダッシュ、ゼロは0',()=>{
  expect(countLabel(null)).toBe('—');
  expect(countLabel(0)).toBe('0');
});
