/**
 * Tên tỉnh cũ (trước sáp nhập 2025) cho trạm RYNAN, đọc từ mã tỉnh ở cuối tên trạm ("Phà Cổ Chiên - MCN - BT").
 * stations.province là tỉnh mới, suy từ toạ độ (V11), nên trạm Bến Tre cũ hiện "Vĩnh Long"; người dùng ở đó vẫn quen
 * tên cũ. Chỉ giữ các mã đã đối chiếu: mọi trạm mã BT, TV đều thuộc Vĩnh Long. Các mã khác (HG, KG...) có trạm nằm ở
 * tỉnh không khớp với mã, nên không đoán.
 */
const OLD_PROVINCES: Record<string, { old: string; now: string }> = {
  BT: { old: 'Bến Tre', now: 'Vĩnh Long' },
  TV: { old: 'Trà Vinh', now: 'Vĩnh Long' },
};

/** Tỉnh cũ của trạm, null khi tên không có mã đã biết hoặc tỉnh mới không khớp */
export function oldProvince(stationName: string | null | undefined, province: string | null | undefined): string | null {
  if (!stationName || !province) return null;
  const code = stationName.split(' - ').pop()?.trim() ?? '';
  const entry = OLD_PROVINCES[code];
  return entry && entry.now === province ? entry.old : null;
}

/** "Bến Tre cũ, nay thuộc Vĩnh Long" (không ngoặc, vì nhiều chỗ đã đặt tỉnh trong ngoặc); trạm khác giữ nguyên tỉnh; không có tỉnh thì null */
export function provinceLabel(stationName: string | null | undefined, province: string | null | undefined): string | null {
  if (!province) return null;
  const old = oldProvince(stationName, province);
  return old ? `${old} cũ, nay thuộc ${province}` : province;
}
