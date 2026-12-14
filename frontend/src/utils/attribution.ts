/** Ghi nguồn dữ liệu quan trắc (cam kết với RYNAN khi được cấp dữ liệu) */
export const DATA_SOURCE_CREDIT = 'Dữ liệu quan trắc: RYNAN';

/** Dòng ghi nguồn góc bản đồ Leaflet: nguồn số đo + nền OpenStreetMap */
export const MAP_ATTRIBUTION =
  `${DATA_SOURCE_CREDIT} · &copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a> contributors`;

/** Mức zoom xa nhất của mọi bản đồ: vẫn thấy cả ĐBSCL, không lùi ra cả nước/thế giới */
export const MAP_MIN_ZOOM = 7;
