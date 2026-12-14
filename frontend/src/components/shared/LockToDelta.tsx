import { useEffect } from 'react';
import L from 'leaflet';
import { useMap } from 'react-leaflet';

// Khung ĐBSCL tính cả Phú Quốc, trạm ở TP.HCM và chừa phía đông để popup trạm sát mép đông không bị cắt; không lấy từ lớp tỉnh vì An Giang, Tây Ninh mới kéo khung ra quá xa
const DELTA_BOUNDS = L.latLngBounds([8.4, 103.8], [11.2, 107.5]);

/** Không cho kéo ra ngoài ĐBSCL và không zoom xa hơn mức vừa trọn ĐBSCL trong khung bản đồ */
export function LockToDelta() {
  const map = useMap();
  useEffect(() => {
    map.options.maxBoundsViscosity = 1;
    map.setMaxBounds(DELTA_BOUNDS);
    // Mức zoom xa nhất phụ thuộc cỡ khung, nên tính lại mỗi khi khung đổi cỡ
    const fit = () => map.setMinZoom(map.getBoundsZoom(DELTA_BOUNDS));
    fit();
    map.on('resize', fit);
    return () => { map.off('resize', fit); };
  }, [map]);
  return null;
}
