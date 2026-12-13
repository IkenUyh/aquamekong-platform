import type { SowingCalendar } from '../../api/sowingApi';
import type { FieldProfile } from '../../api/fieldApi';
import { useFieldSowingCalendar, useSowingCalendar } from '../../hooks/useSowingCalendar';
import { formatDay } from '../../utils/salinity';
import {
  basisText, candidateFor, candidateLevel, LEVEL_CLASS, LEVEL_LABEL, pickedText, seasonOffset, suggestionLines,
  type SowingLevel,
} from '../../utils/sowingCalendar';
import { Disclaimer } from '../Disclaimer';

/** Mốc tháng trên dải ngày gieo (ngày thứ mấy kể từ 01/09, như seasonOffset) */
const MONTHS = [['T9', 0], ['T10', 30], ['T11', 61], ['T12', 91], ['T1', 122], ['T2', 153]] as const;
const SPAN = 185;
const LEGEND: SowingLevel[] = ['GOOD', 'SOME', 'BAD'];

/**
 * Dải màu các ngày gieo 01/09 → 28/02: mỗi ô là một ngày gieo thử trên các mùa khô đã qua. Bấm một ô để chọn ngày đó
 * (khi có onPick). Ngày đã chọn có câu "Gieo ngày này: trổ khoảng ..., 2/5 năm gặp mặn ...".
 */
export function SowingStrip({ calendar: cal, plantedOn, onPick, disclaimer = true }: {
  calendar: SowingCalendar;
  plantedOn?: string | null;
  onPick?: (date: string) => void;
  /** false khi nơi chứa đã có lời nhắc tham khảo (thẻ ruộng), để khỏi lặp */
  disclaimer?: boolean;
}) {
  const picked = plantedOn ? candidateFor(cal, plantedOn) : null;
  const outside = !!plantedOn && seasonOffset(plantedOn) == null;

  return (
    <div className="space-y-2 text-sm">
      {cal.candidates.length > 0 && (
        <div>
          <div className="flex h-6 gap-px" role="group" aria-label="Ngày gieo từ 01/09 tới 28/02">
            {cal.candidates.map((c) => {
              const level = candidateLevel(c);
              const label = `Gieo ${formatDay(c.sowOn)}: ${c.yearsEvaluated < 3 ? LEVEL_LABEL.UNKNOWN.toLowerCase()
                : `${c.yearsExceeded}/${c.yearsEvaluated} năm trổ gặp mặn`}`;
              const selected = picked?.sowOn === c.sowOn;
              const cls = `flex-1 rounded-sm ${LEVEL_CLASS[level]} ${selected ? 'ring-2 ring-primary ring-offset-1' : ''}`;
              return onPick ? (
                <button key={c.sowOn} type="button" title={label} aria-label={label} aria-pressed={selected}
                  className={cls} onClick={() => onPick(c.sowOn)} />
              ) : (
                <span key={c.sowOn} title={label} className={cls} />
              );
            })}
          </div>
          <div className="relative mt-0.5 h-4 text-[11px] text-gray-500" aria-hidden>
            {MONTHS.map(([name, offset]) => (
              <span key={name} className="absolute" style={{ left: `${(offset / SPAN) * 100}%` }}>{name}</span>
            ))}
          </div>
          <div className="flex flex-wrap gap-x-3 gap-y-0.5 text-[11px] text-gray-500">
            {LEGEND.map((l) => (
              <span key={l} className="inline-flex items-center gap-1">
                <span className={`inline-block h-2 w-2 rounded-sm ${LEVEL_CLASS[l]}`} />{LEVEL_LABEL[l]}
              </span>
            ))}
          </div>
        </div>
      )}

      {picked && <p className="font-medium text-gray-900 num">{pickedText(picked, cal.sensitiveThreshold)}</p>}
      {outside && cal.candidates.length > 0 && (
        <p className="text-gray-500">Ngày gieo ngoài khung 01/09 – 28/02 app thử, chưa đánh giá được.</p>
      )}
      {suggestionLines(cal).map((line) => <p key={line} className="text-gray-700 num">{line}</p>)}
      <p className="text-xs text-gray-500">{basisText(cal)}</p>
      {disclaimer && <Disclaimer />}
    </div>
  );
}

/** Trong form khai ruộng, cạnh ô ngày gieo: chọn ô trên dải để đặt ngày gieo (không có onPick: chỉ xem) */
export function SowingPicker({ stationId, cropCode, varietyDays, plantedOn, onPick }: {
  stationId: number | '';
  cropCode: string;
  varietyDays: string;
  plantedOn: string;
  onPick?: (date: string) => void;
}) {
  const days = Number(varietyDays);
  const ready = stationId !== '' && cropCode !== '' && Number.isInteger(days) && days > 0;
  const { data: cal, isLoading, isError } = useSowingCalendar(
    ready ? { stationId, cropCode, varietyDays: days } : null);
  if (!ready) return <p className="text-xs text-gray-500">Nhập số ngày của giống để xem ngày gieo né mặn ở trạm của ruộng.</p>;
  if (isLoading) return <p className="text-xs text-gray-400">Đang tính lịch gieo né mặn...</p>;
  if (isError || !cal) return null;
  return (
    <div className="rounded-lg border border-gray-200 p-3">
      <p className="mb-2 text-xs font-medium text-gray-700">Ngày gieo né mặn ở trạm {cal.stationName}</p>
      <SowingStrip calendar={cal} plantedOn={plantedOn || null} onPick={onPick} />
    </div>
  );
}

/**
 * Thẻ ruộng: lịch gieo né mặn cho mọi ruộng lúa (cây chia giai đoạn, có số ngày của giống). Chưa gieo hoặc đang
 * trong vụ thì đánh dấu ngày gieo của ruộng; đã quá số ngày của giống thì là lịch cho vụ tới, không đánh dấu.
 * Cây không chia giai đoạn (cây ăn trái, thuỷ sản) không có ngày gieo nên không có lịch.
 */
export function SowingCalendarBlock({ field, className = '', disclaimer = true }: {
  field: FieldProfile; className?: string; disclaimer?: boolean;
}) {
  const show = !!field.stage && field.varietyDays != null && field.stationId != null;
  const { data: cal, isError } = useFieldSowingCalendar(show ? field.id : null);
  if (!show || isError || !cal) return null;
  return (
    <div className={className}>
      <p className="mb-2 text-sm font-medium text-gray-900">
        {field.stage?.pastHarvest ? 'Lịch gieo vụ tới' : 'Lịch gieo né mặn'}
      </p>
      <SowingStrip calendar={cal} plantedOn={field.stage?.pastHarvest ? null : field.plantedOn} disclaimer={disclaimer} />
    </div>
  );
}
