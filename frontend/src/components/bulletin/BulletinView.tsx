import React, { useState } from 'react';
import { CircleCheck, CircleHelp, Download, OctagonX, Share2, TriangleAlert, type LucideIcon } from 'lucide-react';
import type { BulletinDto, BulletinRow, BulletinStation } from '../../api/bulletinApi';
import { isNativeApp } from '../../platform';
import { dayLabel } from '../../utils/actionPlan';
import { bulletinImageFilename, formatBulletinClock, renderBulletinPng } from '../../utils/bulletinImage';
import { canShareImageFile, shareOrDownloadBulletinImage } from '../../utils/bulletinShare';
import { BIG_BUTTON, FARMER_DAY_CHIP, farmerDayLabel, farmerDayRiskText, farmerVerdict } from '../../utils/farmerMode';
import { FERTILIZER_DISCLAIMER } from '../../utils/fertilizerPlan';
import { formatDay, formatMeasuredAt, formatNumber } from '../../utils/salinity';
import { Disclaimer } from '../Disclaimer';
import { provinceLabel } from '../../utils/province';

const VERDICT_ICON: Record<ReturnType<typeof farmerVerdict>['icon'], LucideIcon> = {
  ok: CircleCheck,
  warn: TriangleAlert,
  stop: OctagonX,
  unknown: CircleHelp,
};

function thresholdLabel(row: BulletinRow): string {
  if (row.minThreshold != null) {
    return `Khoảng nuôi ${formatNumber(row.minThreshold)}–${formatNumber(row.threshold)}‰`;
  }
  return `Ngưỡng ≤ ${formatNumber(row.threshold)}‰`;
}

function stationStatusLine(station: BulletinStation): string {
  if (station.reporting && station.latestSalinity != null && station.latestMeasuredAt) {
    return `Mặn mới nhất: ${formatNumber(station.latestSalinity)}‰ (${formatMeasuredAt(station.latestMeasuredAt)})`;
  }
  if (station.latestMeasuredAt) {
    return `Mất tín hiệu · số đo cuối ${formatMeasuredAt(station.latestMeasuredAt)}`;
  }
  return 'Chưa có số đo mới';
}

function ExportImageAction({ bulletin, shareUrl }: { bulletin: BulletinDto; shareUrl?: string | null }) {
  const [busy, setBusy] = useState(false);
  const [notice, setNotice] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);

  const canShareFile = canShareImageFile();
  if (isNativeApp && !canShareFile) {
    return (
      <p className="text-lg text-gray-700">
        Bản app chưa chia sẻ thẳng ảnh được. Mở trang web trên trình duyệt để xuất ảnh gửi nhóm Zalo.
      </p>
    );
  }

  const handleExport = async () => {
    setBusy(true);
    setNotice(null);
    setError(null);
    try {
      const blob = await renderBulletinPng(bulletin, shareUrl);
      const filename = bulletinImageFilename(bulletin);
      const outcome = await shareOrDownloadBulletinImage(
        blob,
        filename,
        bulletin.title,
        `${bulletin.title} (${formatDay(bulletin.fromDate)}–${formatDay(bulletin.untilDate)})`,
      );
      if (outcome === 'shared') {
        setNotice('Đã mở hộp thoại chia sẻ ảnh.');
      } else if (outcome === 'downloaded') {
        setNotice('Đã tải ảnh bản tin về máy, chọn ảnh vừa lưu để gửi vào nhóm Zalo.');
      } else if (outcome === 'unsupported-native') {
        setNotice('Bản app chưa chia sẻ thẳng ảnh được. Mở trang web trên trình duyệt để xuất ảnh gửi nhóm Zalo.');
      }
    } catch (err) {
      setError(err instanceof Error ? err.message : 'Không xuất được ảnh bản tin.');
    } finally {
      setBusy(false);
    }
  };

  const Icon = canShareFile ? Share2 : Download;

  return (
    <div className="space-y-3">
      <button
        type="button"
        disabled={busy}
        onClick={() => void handleExport()}
        className={`${BIG_BUTTON} inline-flex w-full items-center justify-center gap-2 bg-primary text-white hover:bg-primary-700 disabled:opacity-60`}
      >
        <Icon className="h-6 w-6 shrink-0" aria-hidden="true" />
        {busy ? 'Đang tạo ảnh...' : (canShareFile ? 'Chia sẻ ảnh vào Zalo' : 'Xuất ảnh gửi nhóm Zalo')}
      </button>
      {notice && (
        <p role="status" className="rounded-xl border-2 border-primary-200 bg-primary-50 px-4 py-3 text-lg text-gray-900">
          {notice}
        </p>
      )}
      {error && (
        <p role="alert" className="rounded-xl border-2 border-red-300 bg-red-50 px-4 py-3 text-lg text-red-900">
          {error}
        </p>
      )}
    </div>
  );
}

/**
 * Hiển thị bản tin HTX theo phong cách chế độ Nông dân: chữ từ 18px, nút cao tối thiểu 48px,
 * không biểu đồ, không bản đồ. Dùng chung cho trang xem trước của chủ tài khoản và link công khai.
 */
export function BulletinView({
  bulletin,
  shareUrl,
  emptySlot,
}: {
  bulletin: BulletinDto;
  shareUrl?: string | null;
  emptySlot?: React.ReactNode;
}) {
  const overall = farmerVerdict(bulletin.summary.overallVerdict);
  const OverallIcon = VERDICT_ICON[overall.icon];

  return (
    <article className="space-y-6 text-lg text-gray-900">
      <header className="space-y-2">
        <h1 className="text-2xl font-bold text-gray-900">{bulletin.title}</h1>
        <p className="text-lg text-gray-700 num">
          Kỳ 7 ngày: {formatDay(bulletin.fromDate)}–{formatDay(bulletin.untilDate)} · Cập nhật lúc{' '}
          {formatBulletinClock(bulletin.generatedAt)}
        </p>
      </header>

      <section aria-label="Tóm tắt 7 ngày" className={`rounded-2xl border-2 p-5 space-y-3 ${overall.card}`}>
        <div className="flex items-start gap-4">
          <OverallIcon className="h-12 w-12 shrink-0 mt-0.5" aria-hidden="true" />
          <div className="min-w-0 flex-1 space-y-1">
            <p className="text-2xl font-bold leading-snug">{overall.label}</p>
            <p className="text-lg num">
              {bulletin.summary.stationCount} trạm · {bulletin.summary.rowCount} theo dõi
            </p>
          </div>
        </div>

        {bulletin.summary.attentionCrops.length > 0 ? (
          <p className="text-lg font-semibold">
            Cây cần chú ý: {bulletin.summary.attentionCrops.join(', ')}
          </p>
        ) : bulletin.summary.rowCount > 0 ? (
          <p className="text-lg">Chưa thấy cây nào vượt ngưỡng trong 7 ngày tới.</p>
        ) : null}

        {bulletin.summary.delayFertilizerCount > 0 && (
          <p className="rounded-xl border-2 border-yellow-500 bg-yellow-50 px-4 py-3 text-lg font-semibold text-yellow-900">
            Có {bulletin.summary.delayFertilizerCount} theo dõi nên hoãn bón phân vì nước mặn.
          </p>
        )}
      </section>

      {bulletin.stations.length > 0 && (
        <ExportImageAction bulletin={bulletin} shareUrl={shareUrl} />
      )}

      {bulletin.stations.length === 0 ? (
        emptySlot ?? (
          <div className="rounded-2xl border-2 border-gray-300 bg-white p-5 text-lg text-gray-800">
            Tài khoản này chưa theo dõi trạm nào nên chưa có số liệu trong bản tin.
          </div>
        )
      ) : (
        <div className="space-y-5">
          {bulletin.stations.map((station) => {
            const stVerdict = farmerVerdict(station.verdict);
            return (
              <section
                key={station.stationId}
                className="rounded-2xl border-2 border-gray-300 bg-white p-5 space-y-5"
              >
                <div className="flex flex-wrap items-start justify-between gap-3">
                  <div className="min-w-0 space-y-1">
                    <h2 className="text-xl font-bold text-primary">
                      Trạm {station.stationName}
                      {station.province ? ` · ${provinceLabel(station.stationName, station.province)}` : ''}
                    </h2>
                    <p className={`text-lg num ${station.reporting ? 'text-gray-700' : 'font-semibold text-yellow-900'}`}>
                      {stationStatusLine(station)}
                    </p>
                  </div>
                  <span className={`rounded-xl border-2 px-3 py-1.5 text-lg font-semibold ${stVerdict.card}`}>
                    {stVerdict.label}
                  </span>
                </div>

                <div className="divide-y-2 divide-gray-200">
                  {station.rows.map((row, idx) => {
                    const rowVerdict = farmerVerdict(row.verdict);
                    const today = row.days[0]?.date ?? '';
                    return (
                      <div key={`${row.cropLabel}-${row.fieldName ?? idx}`} className="pt-4 first:pt-0 space-y-3">
                        <div className="flex flex-wrap items-start justify-between gap-2">
                          <div className="min-w-0 space-y-1">
                            <h3 className="text-xl font-bold text-gray-900">
                              {row.cropLabel}
                              {row.stageName ? ` (${row.stageName.toLowerCase()})` : ''}
                              {row.fieldName ? ` · ${row.fieldName}` : ''}
                            </h3>
                            <p className="text-lg text-gray-700 num">{thresholdLabel(row)}</p>
                          </div>
                          <span className={`rounded-xl border-2 px-3 py-1 text-lg font-semibold ${rowVerdict.card}`}>
                            {rowVerdict.label}
                          </span>
                        </div>

                        <p className="text-lg font-semibold text-gray-900 leading-relaxed">{row.headline}</p>

                        {row.safeDaysText && (
                          <p className="text-lg font-semibold text-green-900 num">
                            Ngày lấy nước được: {row.safeDaysText}
                          </p>
                        )}

                        {row.waterNotes.length > 0 && (
                          <ul className="space-y-1.5 text-lg text-gray-800">
                            {row.waterNotes.map((note, i) => (
                              <li key={i} className="leading-relaxed">- {note}</li>
                            ))}
                          </ul>
                        )}

                        {row.fertilizerNotes.length > 0 && (
                          <div className="rounded-xl border-2 border-yellow-400 bg-yellow-50 p-4 space-y-2">
                            <p className="text-lg font-bold text-yellow-900">
                              {row.delayFertilizer ? 'Phân bón: nên hoãn bón' : 'Lưu ý phân bón'}
                            </p>
                            <ul className="space-y-1.5 text-lg text-gray-900">
                              {row.fertilizerNotes.map((note, i) => (
                                <li key={i} className="leading-relaxed">- {note}</li>
                              ))}
                            </ul>
                          </div>
                        )}

                        {row.days.length > 0 && (
                          <ul className="grid grid-cols-2 gap-2 sm:grid-cols-4 pt-1">
                            {row.days.map((d) => (
                              <li key={d.date} className={`rounded-xl border-2 px-3 py-2 ${FARMER_DAY_CHIP[d.status]}`}>
                                <p className="text-lg num">{dayLabel(d.date, today)}</p>
                                <p className="text-lg font-bold leading-snug">{farmerDayLabel(d, row.aquaculture)}</p>
                                {d.salinity != null && (
                                  <p className="text-lg num">{formatNumber(d.salinity)}‰</p>
                                )}
                                {farmerDayRiskText(d) && <p className="text-base num">{farmerDayRiskText(d)}</p>}
                              </li>
                            ))}
                          </ul>
                        )}
                      </div>
                    );
                  })}
                </div>
              </section>
            );
          })}
        </div>
      )}

      <footer className="space-y-3 pt-2">
        {bulletin.hasFertilizerAdvice && (
          <p className="text-lg text-gray-700">{FERTILIZER_DISCLAIMER}</p>
        )}
        <Disclaimer large />
      </footer>
    </article>
  );
}
