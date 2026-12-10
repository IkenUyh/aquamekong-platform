import { describe, expect, it } from 'vitest';
import { fitNav, NAV_ITEMS, topRoleLabel, visibleNavItems } from './navItems';

describe('topRoleLabel', () => {
  it('shows only the highest role of an account with several', () => {
    expect(topRoleLabel(['ROLE_USER', 'ROLE_ADMIN'])).toBe('Quản trị');
    expect(topRoleLabel(['ROLE_USER', 'ROLE_OPERATOR'])).toBe('Vận hành');
    expect(topRoleLabel(['ROLE_USER'])).toBe('Người dùng');
  });

  it('has no label without roles', () => {
    expect(topRoleLabel(undefined)).toBeUndefined();
    expect(topRoleLabel([])).toBeUndefined();
  });
});

describe('visibleNavItems', () => {
  const staff = (...roles: string[]) => roles.includes('ROLE_ADMIN');
  const guest = () => false;
  const paths = (farmer: boolean, hasRole: (...r: string[]) => boolean) =>
    visibleNavItems(NAV_ITEMS, hasRole, farmer).map((i) => i.path);

  it('shows every page the account may open when farmer mode is off', () => {
    expect(paths(false, staff)).toEqual(expect.arrayContaining(['/reports', '/replay', '/developers', '/admin']));
    expect(paths(false, guest)).toContain('/developers');
    expect(paths(false, guest)).not.toContain('/admin');
  });

  it('hides replay, reports, developers and admin in farmer mode, even for staff', () => {
    const shown = paths(true, staff);
    expect(shown).not.toContain('/reports');
    expect(shown).not.toContain('/replay');
    expect(shown).not.toContain('/developers');
    expect(shown).not.toContain('/admin');
    expect(shown).toEqual(expect.arrayContaining(['/', '/fields', '/map', '/forecast', '/alerts']));
  });
});

describe('fitNav', () => {
  const full = [100, 120, 130];
  const short = [60, 50, 50];

  it('keeps the full labels while they fit', () => {
    expect(fitNav(350, full, short, 70)).toEqual({ labels: 'full', inline: 3 });
  });

  it('switches every tab to its short label before hiding any', () => {
    expect(fitNav(349, full, short, 70)).toEqual({ labels: 'short', inline: 3 });
    expect(fitNav(160, full, short, 70)).toEqual({ labels: 'short', inline: 3 });
  });

  it('moves the last tabs into "Thêm", leaving room for the button', () => {
    // Thêm 20 + 60 + 50 = 130 vừa 159, thêm tab thứ ba (50) thì không
    expect(fitNav(159, full, short, 20)).toEqual({ labels: 'short', inline: 2 });
    // Thêm 70 + 60 = 130 vừa 159
    expect(fitNav(159, full, short, 70)).toEqual({ labels: 'short', inline: 1 });
    expect(fitNav(129, full, short, 70)).toEqual({ labels: 'short', inline: 0 });
  });
});
