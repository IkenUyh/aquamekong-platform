import { describe, expect, it } from 'vitest';
import { oldProvince, provinceLabel } from './province';

describe('provinceLabel', () => {
  it('names the old province of Ben Tre and Tra Vinh stations', () => {
    expect(provinceLabel('Phà Cổ Chiên - MCN - BT', 'Vĩnh Long')).toBe('Bến Tre cũ, nay thuộc Vĩnh Long');
    expect(provinceLabel('Hòa Minh - CT - TV', 'Vĩnh Long')).toBe('Trà Vinh cũ, nay thuộc Vĩnh Long');
  });

  it('reads only the last part of the name, not the district code', () => {
    // CT ở giữa là huyện Châu Thành, không phải Cần Thơ
    expect(oldProvince('Hòa Minh - CT - TV', 'Vĩnh Long')).toBe('Trà Vinh');
    expect(provinceLabel('Cống Rạch Ráng - Bình Điền', 'Cà Mau')).toBe('Cà Mau');
  });

  it('does not guess when the code and the new province disagree, or for unknown codes', () => {
    expect(provinceLabel('Trạm X - BT', 'Cần Thơ')).toBe('Cần Thơ');
    expect(provinceLabel('Phú Hữu - CT - HG', 'Cần Thơ')).toBe('Cần Thơ');
    expect(provinceLabel('Phà Cổ Chiên - MCN - BT', null)).toBeNull();
    expect(provinceLabel(undefined, 'Vĩnh Long')).toBe('Vĩnh Long');
  });
});
