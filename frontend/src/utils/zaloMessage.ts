import type { BulletinDto, BulletinRow, BulletinStation } from '../api/bulletinApi';
import { formatDay, formatNumber } from './salinity';

/**
 * Tin nhắn chữ gửi nhóm Zalo, soạn từ bản tin 7 ngày: tên người gửi (doanh nghiệp, HTX) ở đầu, mỗi trạm × cây một dòng.
 * App chưa gửi Zalo tự động (chưa có Zalo OA): người dùng sao chép rồi dán vào nhóm.
 * Chỉ dùng số trong bản tin (ngày vượt ngưỡng, ngày trữ nước cuối cùng của backend), không tự suy thêm.
 */

/**
 * "Phà Cổ Chiên - MCN - BT" -> "Phà Cổ Chiên": tin nhắn đọc trên điện thoại, mã huyện/tỉnh ở cuối tên không cần.
 * Chỉ bỏ các đoạn viết hoa ở cuối: "GSMT - Vĩnh Thuận" giữ nguyên (bỏ đoạn đầu thì chỉ còn "GSMT"), "Âu Thuyền - HL -
 * Xẻo Rô" cũng vậy (HL/TL là hạ lưu/thượng lưu của cùng một âu).
 */
export function shortStationName(name: string): string {
  const parts = name.split(' - ').map((p) => p.trim());
  while (parts.length > 1 && parts[parts.length - 1] === parts[parts.length - 1].toUpperCase()) parts.pop();
  return parts.join(' - ') || name;
}

/** Các ruộng cùng trạm, cùng cây, cùng ngưỡng cho cùng một câu: gộp lại để tin không lặp 5 lần */
function distinctRows(rows: BulletinRow[]): BulletinRow[] {
  const seen = new Set<string>();
  return rows.filter((r) => {
    const key = `${r.cropLabel}|${r.threshold}|${r.minThreshold}|${r.verdict}|${r.fillBy}`;
    if (seen.has(key)) return false;
    seen.add(key);
    return true;
  });
}

function limitText(row: BulletinRow): string {
  return row.minThreshold != null
    // Tên trong bảng crops đã có "Nuôi" ("Nuôi tôm càng xanh"): bỏ đi cho khỏi thành "khoảng nuôi nuôi tôm"
    ? `khoảng nuôi ${row.cropLabel.toLowerCase().replace(/^nuôi\s+/, '')} ${formatNumber(row.minThreshold)}–${formatNumber(row.threshold)}‰`
    : `ngưỡng ${row.cropLabel.toLowerCase()} ${formatNumber(row.threshold)}‰`;
}

/** Ruộng lúa: lấy nước vào ruộng, bơm từ kênh (không trữ vào ao, mương vườn như vườn cây) */
function isRice(row: BulletinRow): boolean {
  return /^lúa/i.test(row.cropLabel.trim());
}

function rowLine(station: BulletinStation, row: BulletinRow, from: string, until: string): string {
  const place = shortStationName(station.stationName);
  if (!station.reporting) {
    return `Trạm ${place} chưa có số đo mới, kiểm tra độ mặn trước khi lấy nước.`;
  }
  const exceed = row.days.find((d) => d.status === 'EXCEED');
  const risk = row.days.find((d) => d.status === 'RISK');
  if (exceed) {
    if (row.aquaculture) {
      return `Độ mặn tại ${place} dự kiến ra ngoài ${limitText(row)} từ ngày ${formatDay(exceed.date)}, ngưng lấy nước vào ao nuôi.`;
    }
    const store = isRice(row)
      ? (row.fillBy
        ? `nên lấy nước vào ruộng chậm nhất ngày ${formatDay(row.fillBy)}, ngưng bơm nước kênh từ ngày ${formatDay(exceed.date)}`
        : 'ngưng bơm nước kênh vào ruộng')
      : row.fillBy
        ? `nên trữ nước ngọt vào ao, mương vườn chậm nhất ngày ${formatDay(row.fillBy)}`
        : 'nên dùng nước đã trữ trong ao, mương vườn, ngưng lấy nước sông';
    return `Mặn tại ${place} dự kiến vượt ${limitText(row)} từ ngày ${formatDay(exceed.date)}, ${store}.`;
  }
  if (risk) {
    return `Mặn tại ${place} có thể vượt ${limitText(row)} từ ngày ${formatDay(risk.date)}, đo mặn trước khi lấy nước và trữ sẵn nước ngọt.`;
  }
  if (row.days.length > 0 && row.days.every((d) => d.status === 'SAFE')) {
    return `Nước sông tại ${place} dưới ${limitText(row)} cả tuần (${formatDay(from)}–${formatDay(until)}), lấy nước được.`;
  }
  return `Trạm ${place} chưa đủ dự báo cho cả tuần, kiểm tra độ mặn trước khi lấy nước.`;
}

/**
 * @param sender tên hiện ở đầu tin (tên đầy đủ của tài khoản); trống thì không có phần "[...] báo"
 * @param shareUrl link bản tin chỉ đọc, nếu đã tạo
 */
export function zaloMessage(bulletin: BulletinDto, sender: string | null | undefined, shareUrl?: string | null): string {
  const name = sender?.trim();
  const lines = bulletin.stations.flatMap((s) =>
    distinctRows(s.rows).map((r) => `- ${rowLine(s, r, bulletin.fromDate, bulletin.untilDate)}`));
  const head = `${name ? `[${name}] báo` : 'Bản tin độ mặn'} (${formatDay(bulletin.fromDate)}–${formatDay(bulletin.untilDate)}):`;
  return [
    head,
    ...lines,
    ...(shareUrl ? [`Xem chi tiết: ${shareUrl}`] : []),
    'Nguồn: AquaMekong. Dự báo để tham khảo, đối chiếu thông báo của địa phương trước khi lấy hoặc trữ nước.',
  ].join('\n');
}
