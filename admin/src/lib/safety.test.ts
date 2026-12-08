import {it,expect,vi} from 'vitest';
import {api,adminPaths,performReleaseAction,importRelease} from './api';
it('WP5-X01 利用者APIへのパス逸脱を拒否',async()=>{const f=vi.fn();await expect(api('/admin/v1/../../v1/me','GET',undefined,undefined,f)).rejects.toThrow();expect(f).not.toHaveBeenCalled()});
it('WP5-X02 リリースIDをパスとして注入できない',()=>{expect(()=>adminPaths().releases('../users')).toThrow();expect(adminPaths().releases('test-id')).toBe('/admin/v1/apps/test-id/releases')});
it('WP5-X03 危険操作はTOTPなしでは送信しない',async()=>{const send=vi.fn();for(const a of ['approve','halt','rollback'] as const)await expect(performReleaseAction('test-id',a,undefined,send)).rejects.toThrow();expect(send).not.toHaveBeenCalled()});
it('WP5-X04 TOTP付き本番承認は指定APIだけ呼ぶ',async()=>{const send=vi.fn();await performReleaseAction('test-id','approve','123456',send);expect(send).toHaveBeenCalledWith('/admin/v1/releases/test-id/approve','POST',undefined,'123456')});
it('WP5-X05 GitHub取込のタグ入力と空欄拒否',async()=>{const send=vi.fn();await expect(importRelease('test-id',' ',send)).rejects.toThrow();expect(send).not.toHaveBeenCalled();await importRelease('test-id','v1.2.3',send);expect(send).toHaveBeenCalledWith('/admin/v1/apps/test-id/releases/import','POST',{tag:'v1.2.3'})});
