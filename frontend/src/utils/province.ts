/**
 * Tên tỉnh cũ (trước sáp nhập 2025) cho trạm RYNAN, đọc từ mã tỉnh ở cuối tên trạm ("Phà Cổ Chiên - MCN - BT").
 * stations.province là tỉnh mới, suy từ toạ độ (V11), nên trạm Bến Tre cũ hiện "Vĩnh Long"; người dùng ở đó vẫn quen
 * tên cũ. Chỉ giữ các mã đã đối chiếu: mọi trạm mã BT, TV đều thuộc Vĩnh Long; trạm mã KG thuộc An Giang (Kiên Giang
 * nhập vào An Giang), trừ một trạm toạ độ rơi sang Cần Thơ, nên vẫn so tỉnh mới. HG có trạm ở ba tỉnh, không đoán.
 */
const OLD_PROVINCES: Record<string, { old: string; now: string }> = {
  BT: { old: 'Bến Tre', now: 'Vĩnh Long' },
  TV: { old: 'Trà Vinh', now: 'Vĩnh Long' },
  KG: { old: 'Kiên Giang', now: 'An Giang' },
};

/** Tỉnh cũ của trạm, null khi tên không có mã đã biết hoặc tỉnh mới không khớp */
export function oldProvince(stationName: string | null | undefined, province: string | null | undefined): string | null {
  if (!stationName || !province) return null;
  const code = stationName.split(' - ').pop()?.trim() ?? '';
  const entry = OLD_PROVINCES[code];
  return entry && entry.now === province ? entry.old : null;
}

/** "An Giang (Kiên Giang cũ)"; trạm khác giữ nguyên tỉnh; không có tỉnh thì null. Có ngoặc, nên đừng đặt trong ngoặc nữa */
export function provinceLabel(stationName: string | null | undefined, province: string | null | undefined): string | null {
  if (!province) return null;
  const old = oldProvince(stationName, province);
  return old ? `${province} (${old} cũ)` : province;
}
