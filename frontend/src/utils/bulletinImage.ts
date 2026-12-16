import type { BulletinDto, BulletinRow, BulletinStation } from '../api/bulletinApi';
import type { PlanVerdict, WaterDayStatus } from '../api/fieldApi';
import { DISCLAIMER_TEXT } from '../components/Disclaimer';
import { dayLabel } from './actionPlan';
import { farmerDayLabel, farmerDayRiskText, farmerVerdict } from './farmerMode';
import { FERTILIZER_DISCLAIMER } from './fertilizerPlan';
import { formatDay, formatMeasuredAt, formatNumber } from './salinity';
import { provinceLabel } from './province';

const WIDTH = 1080;
const PADDING_X = 48;
const CONTENT_W = WIDTH - PADDING_X * 2;
/** Ô ngày: thứ, nhãn, độ mặn và dòng "có thể tới" của ô Có thể mặn */
const DAY_CELL_H = 144;
const FONT_FAMILY = `'Inter', 'Noto Sans', 'Segoe UI', system-ui, -apple-system, sans-serif`;

const VERDICT_PALETTE: Record<PlanVerdict, { bg: string; border: string; text: string }> = {
  GREEN: { bg: '#f0fdf4', border: '#86efac', text: '#14532d' },
  YELLOW: { bg: '#fefce8', border: '#facc15', text: '#713f12' },
  RED: { bg: '#fef2f2', border: '#f87171', text: '#7f1d1d' },
  GREY: { bg: '#f8fafc', border: '#cbd5e1', text: '#1e293b' },
};

const DAY_PALETTE: Record<WaterDayStatus, { bg: string; border: string; text: string }> = {
  SAFE: { bg: '#f0fdf4', border: '#4ade80', text: '#14532d' },
  RISK: { bg: '#fefce8', border: '#eab308', text: '#713f12' },
  EXCEED: { bg: '#fee2e2', border: '#f87171', text: '#7f1d1d' },
  UNKNOWN: { bg: '#f3f4f6', border: '#d1d5db', text: '#1f2937' },
};

export function bulletinImageFilename(bulletin: Pick<BulletinDto, 'fromDate'>): string {
  const stamp = bulletin.fromDate || new Date().toISOString().slice(0, 10);
  return `ban-tin-do-man-${stamp}.png`;
}

export function formatBulletinClock(iso: string): string {
  const d = new Date(iso);
  if (Number.isNaN(d.getTime())) return iso;
  const pad = (n: number) => String(n).padStart(2, '0');
  return `${pad(d.getHours())}:${pad(d.getMinutes())} ngày ${pad(d.getDate())}/${pad(d.getMonth() + 1)}/${d.getFullYear()}`;
}

/** Tách đoạn văn theo độ rộng tối đa (giữ nguyên dấu tiếng Việt, cắt cả chuỗi URL dài không có khoảng trắng) */
export function wrapLines(
  text: string,
  maxWidth: number,
  measureWidth: (candidate: string) => number,
): string[] {
  const clean = text.trim();
  if (!clean) return [];
  const lines: string[] = [];
  for (const paragraph of clean.split(/\r?\n/)) {
    const words = paragraph.split(/\s+/).filter(Boolean);
    if (words.length === 0) continue;
    let current = '';
    for (const word of words) {
      const candidate = current ? `${current} ${word}` : word;
      if (measureWidth(candidate) <= maxWidth) {
        current = candidate;
        continue;
      }
      if (current) {
        lines.push(current);
        current = '';
      }
      if (measureWidth(word) <= maxWidth) {
        current = word;
      } else {
        // Bẻ chuỗi dài như URL chia sẻ
        let chunk = '';
        for (const ch of word) {
          const next = chunk + ch;
          if (chunk && measureWidth(next) > maxWidth) {
            lines.push(chunk);
            chunk = ch;
          } else {
            chunk = next;
          }
        }
        current = chunk;
      }
    }
    if (current) lines.push(current);
  }
  return lines;
}

function fontSpec(size: number, weight: 400 | 600 | 700 = 400): string {
  return `${weight} ${size}px ${FONT_FAMILY}`;
}

function roundRectPath(
  ctx: CanvasRenderingContext2D,
  x: number,
  y: number,
  w: number,
  h: number,
  r: number,
): void {
  const radius = Math.min(r, w / 2, h / 2);
  ctx.beginPath();
  ctx.moveTo(x + radius, y);
  ctx.arcTo(x + w, y, x + w, y + h, radius);
  ctx.arcTo(x + w, y + h, x, y + h, radius);
  ctx.arcTo(x, y + h, x, y, radius);
  ctx.arcTo(x, y, x + w, y, radius);
  ctx.closePath();
}

function drawBox(
  ctx: CanvasRenderingContext2D,
  x: number,
  y: number,
  w: number,
  h: number,
  r: number,
  fill: string,
  stroke?: string,
  lineWidth = 2,
): void {
  roundRectPath(ctx, x, y, w, h, r);
  ctx.fillStyle = fill;
  ctx.fill();
  if (stroke) {
    ctx.lineWidth = lineWidth;
    ctx.strokeStyle = stroke;
    ctx.stroke();
  }
}

function formatThresholdText(row: BulletinRow): string {
  if (row.minThreshold != null) {
    return `Khoảng nuôi ${formatNumber(row.minThreshold)}–${formatNumber(row.threshold)}‰`;
  }
  return `Ngưỡng ≤ ${formatNumber(row.threshold)}‰`;
}

function stationMeasureLine(station: BulletinStation): string {
  if (station.reporting && station.latestSalinity != null && station.latestMeasuredAt) {
    return `Mặn mới nhất: ${formatNumber(station.latestSalinity)}‰ (${formatMeasuredAt(station.latestMeasuredAt)})`;
  }
  if (station.latestMeasuredAt) {
    return `Mất tín hiệu · số đo cuối ${formatMeasuredAt(station.latestMeasuredAt)}`;
  }
  return 'Chưa có số đo mới';
}

interface LayoutMetrics {
  totalHeight: number;
  headerHeight: number;
  titleLines: string[];
  summaryHeight: number;
  attentionLines: string[];
  stationHeights: number[];
  shareBoxHeight: number;
  shareLines: string[];
  disclaimerLines: string[];
  fertDisclaimerLines: string[];
}

function measureRowHeight(
  ctx: CanvasRenderingContext2D,
  row: BulletinRow,
  innerW: number,
): number {
  let h = 24;
  ctx.font = fontSpec(30, 700);
  const titleParts = [row.cropLabel];
  if (row.stageName) titleParts[0] = `${row.cropLabel} (${row.stageName.toLowerCase()})`;
  if (row.fieldName) titleParts.push(row.fieldName);
  const headLines = wrapLines(`${titleParts.join(' · ')} — ${formatThresholdText(row)}`, innerW - 260, (s) => ctx.measureText(s).width);
  h += Math.max(1, headLines.length) * 38 + 12;

  ctx.font = fontSpec(27, 600);
  const headlineLines = wrapLines(row.headline, innerW, (s) => ctx.measureText(s).width);
  h += headlineLines.length * 36 + 10;

  if (row.safeDaysText) {
    ctx.font = fontSpec(25, 600);
    const safeLines = wrapLines(`Lấy nước được: ${row.safeDaysText}`, innerW, (s) => ctx.measureText(s).width);
    h += safeLines.length * 34 + 8;
  }

  for (const note of row.waterNotes) {
    ctx.font = fontSpec(24, 400);
    const lines = wrapLines(`- ${note}`, innerW, (s) => ctx.measureText(s).width);
    h += lines.length * 32 + 6;
  }

  if (row.fertilizerNotes.length > 0) {
    ctx.font = fontSpec(24, 400);
    let fertH = 54;
    for (const note of row.fertilizerNotes) {
      const lines = wrapLines(`- ${note}`, innerW - 36, (s) => ctx.measureText(s).width);
      fertH += lines.length * 32 + 6;
    }
    h += fertH + 14;
  }

  if (row.days.length > 0) {
    const rowsCount = Math.ceil(row.days.length / 4);
    h += 10 + rowsCount * DAY_CELL_H + (rowsCount - 1) * 12;
  }

  return h + 20;
}

function computeLayout(
  ctx: CanvasRenderingContext2D,
  bulletin: BulletinDto,
  shareUrl?: string | null,
): LayoutMetrics {
  ctx.font = fontSpec(44, 700);
  const titleLines = wrapLines(bulletin.title, CONTENT_W, (s) => ctx.measureText(s).width);
  const headerHeight = 84 + titleLines.length * 56 + 64;

  ctx.font = fontSpec(26, 400);
  const attentionText = bulletin.summary.attentionCrops.length > 0
    ? `Cần chú ý: ${bulletin.summary.attentionCrops.join(', ')}`
    : 'Không có cây trồng nào vượt ngưỡng trong 7 ngày tới.';
  const attentionLines = wrapLines(attentionText, CONTENT_W - 56, (s) => ctx.measureText(s).width);
  const hasDelayFert = bulletin.summary.delayFertilizerCount > 0;
  const summaryHeight = 96 + attentionLines.length * 36 + (hasDelayFert ? 46 : 0) + 28;

  const stationInnerW = CONTENT_W - 56;
  const stationHeights = bulletin.stations.map((st) => {
    let h = 112;
    for (const row of st.rows) {
      h += measureRowHeight(ctx, row, stationInnerW);
    }
    return h + 16;
  });

  let shareLines: string[] = [];
  let shareBoxHeight = 0;
  if (shareUrl) {
    ctx.font = fontSpec(24, 600);
    shareLines = wrapLines(shareUrl, CONTENT_W - 48, (s) => ctx.measureText(s).width);
    shareBoxHeight = 64 + shareLines.length * 32 + 20;
  }

  ctx.font = fontSpec(22, 400);
  const fertDisclaimerLines = bulletin.hasFertilizerAdvice
    ? wrapLines(`Lưu ý phân bón: ${FERTILIZER_DISCLAIMER}`, CONTENT_W, (s) => ctx.measureText(s).width)
    : [];
  const disclaimerLines = wrapLines(DISCLAIMER_TEXT, CONTENT_W, (s) => ctx.measureText(s).width);

  const stationsTotal = stationHeights.reduce((acc, h) => acc + h + 28, 0);
  const emptyTotal = bulletin.stations.length === 0 ? 150 : 0;
  const footerHeight = 24 + fertDisclaimerLines.length * 30 + (fertDisclaimerLines.length ? 12 : 0) + disclaimerLines.length * 30 + 48;

  const totalHeight =
    headerHeight
    + 28
    + summaryHeight
    + 28
    + stationsTotal
    + emptyTotal
    + (shareBoxHeight > 0 ? shareBoxHeight + 24 : 0)
    + footerHeight;

  return {
    totalHeight,
    headerHeight,
    titleLines,
    summaryHeight,
    attentionLines,
    stationHeights,
    shareBoxHeight,
    shareLines,
    disclaimerLines,
    fertDisclaimerLines,
  };
}

/**
 * Vẽ bản tin dọc (rộng 1080px) bằng Canvas 2D API, không phụ thuộc thư viện chụp DOM ngoài để tránh lỗi CORS font
 * và lỗi `<foreignObject>` trên WebView, đảm bảo chữ to rõ trên điện thoại Zalo và giữ đủ dấu tiếng Việt.
 */
export async function renderBulletinPng(bulletin: BulletinDto, shareUrl?: string | null): Promise<Blob> {
  if (typeof document === 'undefined') {
    throw new Error('Không thể tạo ảnh ngoài trình duyệt.');
  }
  await document.fonts?.ready;

  const measureCanvas = document.createElement('canvas');
  measureCanvas.width = WIDTH;
  measureCanvas.height = 100;
  const mctx = measureCanvas.getContext('2d');
  if (!mctx) throw new Error('Trình duyệt không hỗ trợ Canvas 2D.');
  const layout = computeLayout(mctx, bulletin, shareUrl);

  const canvas = document.createElement('canvas');
  canvas.width = WIDTH;
  canvas.height = Math.ceil(layout.totalHeight);
  const ctx = canvas.getContext('2d');
  if (!ctx) throw new Error('Trình duyệt không hỗ trợ Canvas 2D.');

  ctx.textBaseline = 'top';
  ctx.fillStyle = '#f8fafc';
  ctx.fillRect(0, 0, canvas.width, canvas.height);

  // Header nền navy AquaMekong
  ctx.fillStyle = '#0f3d5e';
  ctx.fillRect(0, 0, WIDTH, layout.headerHeight);
  let y = 34;
  ctx.fillStyle = 'rgba(255,255,255,0.82)';
  ctx.font = fontSpec(24, 600);
  ctx.fillText('AquaMekong · Bản tin vùng nguyên liệu', PADDING_X, y);
  y += 42;

  ctx.fillStyle = '#ffffff';
  ctx.font = fontSpec(44, 700);
  for (const line of layout.titleLines) {
    ctx.fillText(line, PADDING_X, y);
    y += 56;
  }
  y += 8;
  ctx.fillStyle = 'rgba(255,255,255,0.9)';
  ctx.font = fontSpec(25, 400);
  const dateRange = `${formatDay(bulletin.fromDate)}–${formatDay(bulletin.untilDate)} · Lập lúc ${formatBulletinClock(bulletin.generatedAt)}`;
  ctx.fillText(dateRange, PADDING_X, y);

  // Thẻ tóm tắt
  y = layout.headerHeight + 28;
  const overall = farmerVerdict(bulletin.summary.overallVerdict);
  const overallPalette = VERDICT_PALETTE[bulletin.summary.overallVerdict] ?? VERDICT_PALETTE.GREY;
  drawBox(ctx, PADDING_X, y, CONTENT_W, layout.summaryHeight, 18, overallPalette.bg, overallPalette.border, 3);

  let sy = y + 26;
  ctx.fillStyle = overallPalette.text;
  ctx.font = fontSpec(34, 700);
  ctx.fillText(overall.label, PADDING_X + 28, sy);

  const statsText = `${bulletin.summary.stationCount} trạm · ${bulletin.summary.rowCount} theo dõi`;
  ctx.font = fontSpec(25, 600);
  const statsW = ctx.measureText(statsText).width;
  ctx.fillText(statsText, PADDING_X + CONTENT_W - 28 - statsW, sy + 6);
  sy += 56;

  ctx.fillStyle = '#1e293b';
  ctx.font = fontSpec(26, 400);
  for (const line of layout.attentionLines) {
    ctx.fillText(line, PADDING_X + 28, sy);
    sy += 36;
  }
  if (bulletin.summary.delayFertilizerCount > 0) {
    sy += 4;
    ctx.fillStyle = '#92400e';
    ctx.font = fontSpec(26, 700);
    ctx.fillText(`Nên hoãn bón phân ở ${bulletin.summary.delayFertilizerCount} theo dõi do nước mặn`, PADDING_X + 28, sy);
  }
  y += layout.summaryHeight + 28;

  if (bulletin.stations.length === 0) {
    drawBox(ctx, PADDING_X, y, CONTENT_W, 120, 16, '#ffffff', '#cbd5e1', 2);
    ctx.fillStyle = '#334155';
    ctx.font = fontSpec(28, 600);
    ctx.fillText('Chưa có trạm nào được theo dõi để lập bản tin.', PADDING_X + 28, y + 42);
    y += 148;
  }

  // Từng trạm
  bulletin.stations.forEach((station, stationIndex) => {
    const stH = layout.stationHeights[stationIndex];
    drawBox(ctx, PADDING_X, y, CONTENT_W, stH, 18, '#ffffff', '#cbd5e1', 2);
    const innerX = PADDING_X + 28;
    const innerW = CONTENT_W - 56;
    let cy = y + 24;

    ctx.fillStyle = '#0f3d5e';
    ctx.font = fontSpec(36, 700);
    const stationTitle = station.province ? `Trạm ${station.stationName} · ${provinceLabel(station.stationName, station.province)}` : `Trạm ${station.stationName}`;
    ctx.fillText(stationTitle, innerX, cy);
    cy += 46;

    ctx.fillStyle = station.reporting ? '#334155' : '#b45309';
    ctx.font = fontSpec(24, 600);
    ctx.fillText(stationMeasureLine(station), innerX, cy);
    cy += 42;

    station.rows.forEach((row) => {
      ctx.strokeStyle = '#e2e8f0';
      ctx.lineWidth = 2;
      ctx.beginPath();
      ctx.moveTo(innerX, cy);
      ctx.lineTo(innerX + innerW, cy);
      ctx.stroke();
      cy += 22;

      // Nhãn verdict bên phải
      const rowVerdict = farmerVerdict(row.verdict);
      const vp = VERDICT_PALETTE[row.verdict] ?? VERDICT_PALETTE.GREY;
      ctx.font = fontSpec(22, 700);
      const badgeW = Math.min(240, ctx.measureText(rowVerdict.label).width + 32);
      const badgeX = innerX + innerW - badgeW;
      drawBox(ctx, badgeX, cy, badgeW, 42, 10, vp.bg, vp.border, 2);
      ctx.fillStyle = vp.text;
      const lblW = ctx.measureText(rowVerdict.label).width;
      ctx.fillText(rowVerdict.label, badgeX + (badgeW - lblW) / 2, cy + 9);

      // Tên cây + giai đoạn + tên ruộng (nếu bật) + ngưỡng
      ctx.fillStyle = '#0f172a';
      ctx.font = fontSpec(30, 700);
      const titleParts = [row.cropLabel];
      if (row.stageName) titleParts[0] = `${row.cropLabel} (${row.stageName.toLowerCase()})`;
      if (row.fieldName) titleParts.push(row.fieldName);
      const rowTitle = `${titleParts.join(' · ')} — ${formatThresholdText(row)}`;
      const headLines = wrapLines(rowTitle, innerW - badgeW - 16, (s) => ctx.measureText(s).width);
      for (const line of headLines) {
        ctx.fillText(line, innerX, cy + 4);
        cy += 38;
      }
      cy += 10;

      ctx.fillStyle = '#1e293b';
      ctx.font = fontSpec(27, 600);
      for (const line of wrapLines(row.headline, innerW, (s) => ctx.measureText(s).width)) {
        ctx.fillText(line, innerX, cy);
        cy += 36;
      }
      cy += 8;

      if (row.safeDaysText) {
        ctx.fillStyle = '#166534';
        ctx.font = fontSpec(25, 700);
        for (const line of wrapLines(`Lấy nước được: ${row.safeDaysText}`, innerW, (s) => ctx.measureText(s).width)) {
          ctx.fillText(line, innerX, cy);
          cy += 34;
        }
        cy += 6;
      }

      for (const note of row.waterNotes) {
        ctx.fillStyle = '#334155';
        ctx.font = fontSpec(24, 400);
        for (const line of wrapLines(`- ${note}`, innerW, (s) => ctx.measureText(s).width)) {
          ctx.fillText(line, innerX, cy);
          cy += 32;
        }
        cy += 6;
      }

      if (row.fertilizerNotes.length > 0) {
        ctx.font = fontSpec(24, 400);
        const wrappedNotes = row.fertilizerNotes.map((n) => wrapLines(`- ${n}`, innerW - 36, (s) => ctx.measureText(s).width));
        const noteLinesCount = wrappedNotes.reduce((acc, ls) => acc + ls.length, 0);
        const boxH = 54 + noteLinesCount * 32 + row.fertilizerNotes.length * 6;
        drawBox(ctx, innerX, cy, innerW, boxH, 12, '#fffbeb', '#f59e0b', 2);
        let fy = cy + 14;
        ctx.fillStyle = '#92400e';
        ctx.font = fontSpec(24, 700);
        ctx.fillText(row.delayFertilizer ? 'Phân bón (nên hoãn bón):' : 'Lưu ý phân bón:', innerX + 18, fy);
        fy += 34;
        ctx.fillStyle = '#451a03';
        ctx.font = fontSpec(24, 400);
        for (const lines of wrappedNotes) {
          for (const line of lines) {
            ctx.fillText(line, innerX + 18, fy);
            fy += 32;
          }
          fy += 6;
        }
        cy += boxH + 14;
      }

      if (row.days.length > 0) {
        cy += 10;
        const today = row.days[0].date;
        const gap = 12;
        const cellW = (innerW - gap * 3) / 4;
        const cellH = DAY_CELL_H;
        row.days.forEach((d, idx) => {
          const col = idx % 4;
          const rIdx = Math.floor(idx / 4);
          const cx = innerX + col * (cellW + gap);
          const cellY = cy + rIdx * (cellH + gap);
          const dp = DAY_PALETTE[d.status] ?? DAY_PALETTE.UNKNOWN;
          drawBox(ctx, cx, cellY, cellW, cellH, 12, dp.bg, dp.border, 2);

          ctx.fillStyle = dp.text;
          ctx.font = fontSpec(22, 600);
          ctx.fillText(dayLabel(d.date, today), cx + 14, cellY + 12);

          ctx.font = fontSpec(22, 700);
          ctx.fillText(farmerDayLabel(d, row.aquaculture), cx + 14, cellY + 42);

          ctx.font = fontSpec(23, 600);
          const salText = d.salinity != null ? `${formatNumber(d.salinity)}‰` : '—';
          ctx.fillText(salText, cx + 14, cellY + 74);

          const riskText = farmerDayRiskText(d);
          if (riskText) {
            ctx.font = fontSpec(20, 400);
            ctx.fillText(riskText, cx + 14, cellY + 106);
          }
        });
        const rowsCount = Math.ceil(row.days.length / 4);
        cy += rowsCount * cellH + (rowsCount - 1) * gap;
      }

      cy += 20;
    });

    y += stH + 28;
  });

  if (shareUrl && layout.shareBoxHeight > 0) {
    drawBox(ctx, PADDING_X, y, CONTENT_W, layout.shareBoxHeight, 14, '#eef4f8', '#85a9c3', 2);
    let ly = y + 18;
    ctx.fillStyle = '#0f3d5e';
    ctx.font = fontSpec(24, 700);
    ctx.fillText('Link xem bản tin trực tuyến (không cần đăng nhập):', PADDING_X + 24, ly);
    ly += 36;
    ctx.fillStyle = '#0f172a';
    ctx.font = fontSpec(23, 600);
    for (const line of layout.shareLines) {
      ctx.fillText(line, PADDING_X + 24, ly);
      ly += 32;
    }
    y += layout.shareBoxHeight + 24;
  }

  y += 8;
  ctx.font = fontSpec(22, 400);
  if (layout.fertDisclaimerLines.length > 0) {
    ctx.fillStyle = '#334155';
    for (const line of layout.fertDisclaimerLines) {
      ctx.fillText(line, PADDING_X, y);
      y += 30;
    }
    y += 12;
  }

  ctx.fillStyle = '#475569';
  for (const line of layout.disclaimerLines) {
    ctx.fillText(line, PADDING_X, y);
    y += 30;
  }

  return await new Promise<Blob>((resolve, reject) => {
    canvas.toBlob((blob) => {
      if (blob) resolve(blob);
      else reject(new Error('Không xuất được tệp ảnh PNG.'));
    }, 'image/png');
  });
}
