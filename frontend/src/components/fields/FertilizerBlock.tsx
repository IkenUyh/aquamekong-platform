import { useState } from 'react';
import type { Crop } from '../../api/cropApi';
import { apiErrorMessage } from '../../api/client';
import type { FertilizerInfo, FertilizerScheduleItem, FieldFertilizerPlan } from '../../api/fertilizerApi';
import type { FieldProfile } from '../../api/fieldApi';
import {
  useAddFertilizerSchedule,
  useFertilizers,
  useFieldFertilizerPlan,
  useRemoveFertilizerSchedule,
  useResetFertilizerPrice,
  useSaveFertilizerPrice,
  useUpdateFertilizerSchedule,
} from '../../hooks/useFertilizers';
import { formatVnd } from '../../utils/exposure';
import {
  FERTILIZER_DISCLAIMER,
  fertilizerSpecLine,
  formatCostDelta,
  formatPriceDate,
  stageNutrientSummary,
  validatePriceInput,
  validateScheduleInput,
} from '../../utils/fertilizerPlan';
import { formatDay, formatNumber } from '../../utils/salinity';

function todayIso(): string {
  const now = new Date();
  const y = now.getFullYear();
  const m = String(now.getMonth() + 1).padStart(2, '0');
  const d = String(now.getDate()).padStart(2, '0');
  return `${y}-${m}-${d}`;
}

/**
 * Lịch bón phân do người dùng nhập cho một ruộng cây trồng, kèm điều chỉnh theo độ mặn
 * (hoãn bón ngày mặn, đổi KCl sang K₂SO₄, chia nhỏ đạm, bổ sung theo mặn tích luỹ) và chênh lệch chi phí.
 */
export function FertilizerBlock({ field, crop, className = '' }: {
  field: FieldProfile;
  crop: Crop | undefined;
  className?: string;
}) {
  const isCrop = crop == null ? true : crop.category === 'CROP';
  const { data: catalog = [] } = useFertilizers(isCrop);
  const { data: plan, isLoading, isError } = useFieldFertilizerPlan(isCrop ? field.id : null);

  const addMutation = useAddFertilizerSchedule(field.id);
  const updateMutation = useUpdateFertilizerSchedule(field.id);
  const removeMutation = useRemoveFertilizerSchedule(field.id);

  const [formOpen, setFormOpen] = useState(false);
  const [editingId, setEditingId] = useState<number | null>(null);
  const [plannedOn, setPlannedOn] = useState(todayIso);
  const [fertCode, setFertCode] = useState('ure');
  const [amountText, setAmountText] = useState('');
  const [formError, setFormError] = useState<string | null>(null);
  const [pricesOpen, setPricesOpen] = useState(false);

  if (!isCrop || isError || (!isLoading && !plan)) return null;
  if (isLoading || !plan) {
    return <p className={`text-sm text-gray-400 ${className}`}>Đang tải lịch bón phân...</p>;
  }

  const selectedCatalog = catalog.find((f) => f.code === fertCode) ?? catalog[0];
  const spec = selectedCatalog ? fertilizerSpecLine(selectedCatalog) : '';
  const nutrientRefLine = stageNutrientSummary(plan.stageNutrient);
  const busy = addMutation.isPending || updateMutation.isPending || removeMutation.isPending;

  const openAdd = () => {
    setEditingId(null);
    setPlannedOn(todayIso());
    setFertCode(catalog[0]?.code ?? 'ure');
    setAmountText('');
    setFormError(null);
    setFormOpen(true);
  };

  const openEdit = (item: FertilizerScheduleItem) => {
    setEditingId(item.id);
    setPlannedOn(item.plannedOn);
    setFertCode(item.fertilizerCode);
    setAmountText(String(item.amountKg));
    setFormError(null);
    setFormOpen(true);
  };

  const closeForm = () => {
    setFormOpen(false);
    setEditingId(null);
    setFormError(null);
  };

  const handleSubmit = async (e: React.FormEvent) => {
    e.preventDefault();
    const err = validateScheduleInput(plannedOn, fertCode, amountText);
    if (err) {
      setFormError(err);
      return;
    }
    const req = {
      plannedOn: plannedOn.trim(),
      fertilizerCode: fertCode,
      amountKg: Number(amountText.replace(',', '.')),
    };
    try {
      setFormError(null);
      if (editingId == null) {
        await addMutation.mutateAsync(req);
      } else {
        await updateMutation.mutateAsync({ scheduleId: editingId, req });
      }
      closeForm();
    } catch (submitErr) {
      setFormError(apiErrorMessage(submitErr, 'Không lưu được đợt bón.'));
    }
  };

  const amountNum = Number(amountText.replace(',', '.'));
  const previewPerHa = field.areaHa && Number.isFinite(amountNum) && amountNum > 0
    ? formatNumber(Math.round((amountNum / field.areaHa) * 10) / 10)
    : null;

  return (
    <div className={`space-y-2.5 text-sm ${className}`}>
      <div className="flex flex-wrap items-center justify-between gap-2">
        <h4 className="font-semibold text-gray-800">Lịch bón phân</h4>
        <div className="flex flex-wrap items-center gap-3">
          <button
            type="button"
            onClick={() => setPricesOpen((v) => !v)}
            className="text-xs font-medium text-gray-600 hover:text-primary hover:underline"
          >
            {pricesOpen ? 'Ẩn giá phân' : 'Giá phân'}
          </button>
          <button
            type="button"
            onClick={formOpen ? closeForm : openAdd}
            className="text-xs font-medium text-primary hover:underline"
          >
            {formOpen ? 'Đóng' : '+ Thêm đợt bón'}
          </button>
        </div>
      </div>

      {nutrientRefLine && (
        <p className="text-xs text-gray-500 num" title={plan.stageNutrient?.source ?? undefined}>
          {nutrientRefLine}
        </p>
      )}

      {formOpen && (
        <form onSubmit={handleSubmit} className="space-y-2.5 rounded-md border border-gray-200 bg-gray-50 p-3">
          <div className="grid grid-cols-1 gap-2 sm:grid-cols-3">
            <div>
              <label className="field-label" htmlFor={`fert-date-${field.id}`}>Ngày bón</label>
              <input
                id={`fert-date-${field.id}`}
                type="date"
                value={plannedOn}
                onChange={(e) => setPlannedOn(e.target.value)}
                className="field num"
                required
              />
            </div>
            <div>
              <label className="field-label" htmlFor={`fert-type-${field.id}`}>Loại phân (hoạt chất)</label>
              <select
                id={`fert-type-${field.id}`}
                value={fertCode}
                onChange={(e) => setFertCode(e.target.value)}
                className="field"
              >
                {catalog.map((f) => (
                  <option key={f.code} value={f.code}>{f.name}</option>
                ))}
              </select>
            </div>
            <div>
              <label className="field-label" htmlFor={`fert-kg-${field.id}`}>
                Số kg cả ruộng{previewPerHa ? ` (≈ ${previewPerHa} kg/ha)` : ''}
              </label>
              <input
                id={`fert-kg-${field.id}`}
                type="number"
                step="0.1"
                min="0.1"
                max="100000"
                placeholder="vd. 50"
                value={amountText}
                onChange={(e) => setAmountText(e.target.value)}
                className="field num"
                required
              />
            </div>
          </div>

          {spec && (
            <p className="text-xs text-gray-600 num">
              {spec}
              {selectedCatalog?.note ? ` — ${selectedCatalog.note}` : ''}
            </p>
          )}
          {formError && <p className="text-xs text-red-700">{formError}</p>}

          <div className="flex flex-wrap gap-2">
            <button type="submit" disabled={busy} className="btn-primary px-3 py-1.5 text-xs">
              {editingId == null ? 'Lưu đợt bón' : 'Cập nhật'}
            </button>
            <button type="button" onClick={closeForm} className="btn-secondary px-3 py-1.5 text-xs">
              Huỷ
            </button>
          </div>
        </form>
      )}

      {plan.items.length === 0 ? (
        <p className="text-xs text-gray-500">
          Chưa nhập lịch bón. Thêm đợt bón bạn dự kiến dùng để nhận gợi ý hoãn ngày mặn, đổi loại phân ít muối và tính chênh lệch chi phí.
        </p>
      ) : (
        <ul className="space-y-2">
          {plan.items.map((item) => (
            <ScheduleRow
              key={item.id}
              item={item}
              busy={busy}
              onEdit={() => openEdit(item)}
              onRemove={() => removeMutation.mutate(item.id)}
            />
          ))}
        </ul>
      )}

      {plan.supplements.length > 0 && (
        <ul className="space-y-1 rounded-md border border-gray-200 bg-gray-50 px-3 py-2">
          {plan.supplements.map((s, idx) => (
            <li key={`${s.kind}-${idx}`} className="flex items-start gap-1.5 text-xs text-gray-800 num">
              <span className={`dot mt-1 shrink-0 ${s.priority === 'MEDIUM' ? 'bg-yellow-500' : 'bg-gray-400'}`} aria-hidden="true" />
              <span>{s.message}</span>
            </li>
          ))}
        </ul>
      )}

      {plan.costSummary && <CostSummaryBox plan={plan} />}

      {pricesOpen && (
        <PriceEditor
          fieldId={field.id}
          catalog={catalog}
          customPrices={plan.customPrices}
        />
      )}

      {plan.items.length > 0 && (
        <p className="text-xs text-gray-400">{plan.disclaimer || FERTILIZER_DISCLAIMER}</p>
      )}
    </div>
  );
}

function ScheduleRow({ item, busy, onEdit, onRemove }: {
  item: FertilizerScheduleItem;
  busy: boolean;
  onEdit: () => void;
  onRemove: () => void;
}) {
  const deltaText = formatCostDelta(item.costDeltaVnd);
  return (
    <li className="rounded-md border border-gray-200 px-3 py-2 space-y-1">
      <div className="flex flex-wrap items-baseline justify-between gap-2">
        <p className="font-medium text-gray-900 num">
          {formatDay(item.plannedOn)} · {item.fertilizerName} · {formatNumber(item.amountKg)} kg
          {item.amountKgPerHa != null && (
            <span className="font-normal text-gray-500"> ({formatNumber(item.amountKgPerHa)} kg/ha)</span>
          )}
        </p>
        <div className="flex items-center gap-3 text-xs">
          <button type="button" onClick={onEdit} className="font-medium text-primary hover:underline">Sửa</button>
          <button type="button" disabled={busy} onClick={onRemove} className="font-medium text-gray-500 hover:text-red-700">Xoá</button>
        </div>
      </div>

      {!item.inWindow ? (
        <p className="text-xs text-gray-500">
          {item.past ? 'Đã qua ngày dự kiến.' : 'Ngoài khung dự báo 7 ngày tới, chưa đối chiếu độ mặn.'}
        </p>
      ) : (
        <div className="space-y-0.5 text-xs num">
          {item.delayed && (
            <p className="font-medium text-red-700">
              {item.delayedTo
                ? `Hoãn tới ${formatDay(item.delayedTo)}`
                : 'Hoãn, chưa thấy ngày nước ngọt trong 7 ngày tới'}
              {item.delayReason ? ` (${item.delayReason})` : ''}
            </p>
          )}
          {item.swapped && (
            <p className="text-gray-800">
              Đổi sang <span className="font-medium">{item.adjustedFertilizerName}</span>: khoảng{' '}
              <span className="font-medium">{formatNumber(item.adjustedAmountKg)} kg</span>
              {item.adjustedAmountKgPerHa != null ? ` (${formatNumber(item.adjustedAmountKgPerHa)} kg/ha)` : ''}
            </p>
          )}
          {item.splitParts != null && item.splitGapDays != null && (
            <p className="text-gray-700">
              Chia nhỏ {item.splitParts} lần, mỗi lần {formatNumber(Math.round((item.adjustedAmountKg / item.splitParts) * 10) / 10)} kg, cách nhau khoảng {item.splitGapDays} ngày.
            </p>
          )}
          {!item.delayed && !item.swapped && item.splitParts == null && (
            <p className="text-gray-600">Nước sông thuận lợi ngày {formatDay(item.plannedOn)}, giữ nguyên lịch bón.</p>
          )}
          {item.originalCostVnd != null && item.adjustedCostVnd != null && deltaText && (
            <p className="text-gray-500">
              Chi phí dự kiến: {formatVnd(item.originalCostVnd)}, điều chỉnh {formatVnd(item.adjustedCostVnd)} ({deltaText}).
            </p>
          )}
        </div>
      )}
    </li>
  );
}

function CostSummaryBox({ plan }: { plan: FieldFertilizerPlan }) {
  const cs = plan.costSummary;
  if (!cs) return null;
  const deltaText = formatCostDelta(cs.deltaVnd);
  return (
    <div className="rounded-md border border-gray-200 bg-gray-50 px-3 py-2 text-xs space-y-1 num">
      {cs.originalTotalVnd != null && cs.adjustedTotalVnd != null && deltaText ? (
        <p className="text-gray-800">
          Chi phí 7 ngày tới: lịch cũ <span className="font-medium">{formatVnd(cs.originalTotalVnd)}</span> ·
          điều chỉnh <span className="font-medium">{formatVnd(cs.adjustedTotalVnd)}</span> ·
          chênh lệch <span className="font-medium">{deltaText}</span>
        </p>
      ) : (
        <p className="text-gray-600">Chưa đủ giá phân để tính chênh lệch chi phí tuần này.</p>
      )}
      {cs.incomplete && (
        <p className="text-gray-500">
          Một số loại phân chưa có giá tham khảo mặc định; bấm &ldquo;Giá phân&rdquo; để tự nhập giá địa phương.
        </p>
      )}
      {cs.pricesUsed.length > 0 && (
        <p className="text-gray-400">
          {cs.pricesUsed.map((p) => {
            const asOf = formatPriceDate(p.priceAsOf);
            return `${p.fertilizerName}: ${formatNumber(p.priceVndKg, 0)} đ/kg`
              + (p.isDefault ? (asOf ? ` (tham khảo ${asOf})` : ' (mặc định)') : ' (tự nhập)');
          }).join(' · ')}
        </p>
      )}
    </div>
  );
}

function PriceEditor({ fieldId, catalog, customPrices }: {
  fieldId: number;
  catalog: FertilizerInfo[];
  customPrices: Record<string, number>;
}) {
  const savePrice = useSaveFertilizerPrice(fieldId);
  const resetPrice = useResetFertilizerPrice(fieldId);
  const [drafts, setDrafts] = useState<Record<string, string>>({});
  const [error, setError] = useState<string | null>(null);

  const handleSave = async (code: string, fallbackValue: number | null) => {
    const raw = drafts[code] ?? (customPrices[code] != null ? String(customPrices[code]) : (fallbackValue != null ? String(fallbackValue) : ''));
    const err = validatePriceInput(raw);
    if (err) {
      setError(err);
      return;
    }
    try {
      setError(null);
      await savePrice.mutateAsync({ code, priceVndKg: Number(raw.replace(',', '.')) });
    } catch (e) {
      setError(apiErrorMessage(e, 'Không lưu được giá phân.'));
    }
  };

  return (
    <div className="rounded-md border border-gray-200 p-3 space-y-2 text-xs">
      <div className="flex flex-wrap items-baseline justify-between gap-2">
        <p className="font-semibold text-gray-800">Giá phân bón (đồng/kg)</p>
        <p className="text-gray-500">Sửa theo giá đại lý tại ruộng</p>
      </div>
      {error && <p className="text-red-700">{error}</p>}
      <ul className="space-y-2">
        {catalog.map((f) => {
          const custom = customPrices[f.code];
          const value = drafts[f.code] ?? (custom != null ? String(custom) : (f.defaultPriceVndKg != null ? String(f.defaultPriceVndKg) : ''));
          const asOf = formatPriceDate(f.priceAsOf);
          return (
            <li key={f.code} className="flex flex-col gap-1 border-t border-gray-100 pt-2 first:border-t-0 first:pt-0 sm:flex-row sm:items-center sm:justify-between">
              <div className="min-w-0 flex-1">
                <p className="font-medium text-gray-800">{f.name}</p>
                <p className="text-gray-400 num">
                  {custom != null
                    ? `Đang dùng giá tự nhập (${formatNumber(custom, 0)} đ/kg)`
                    : f.defaultPriceVndKg != null
                      ? `Mặc định ${formatNumber(f.defaultPriceVndKg, 0)} đ/kg${asOf ? ` (${asOf})` : ''}`
                      : 'Chưa có giá mặc định, tự nhập để tính chi phí'}
                </p>
                {f.priceSource && custom == null && (
                  <p className="text-[11px] text-gray-400">{f.priceSource}</p>
                )}
              </div>
              <div className="flex items-center gap-1.5 shrink-0">
                <input
                  type="number"
                  // step="any": với step="100" + min="1" trình duyệt chỉ nhận 1, 101, 201..., nên giá tròn như 12200 bị
                  // đánh dấu :invalid. Kiểm tra > 0 nằm ở validatePriceInput.
                  step="any"
                  min="1"
                  max="10000000"
                  aria-label={`Giá ${f.name} (đồng/kg)`}
                  placeholder="đồng/kg"
                  value={value}
                  onChange={(e) => setDrafts((d) => ({ ...d, [f.code]: e.target.value }))}
                  className="field w-28 py-1 text-xs num"
                />
                <button
                  type="button"
                  disabled={savePrice.isPending}
                  onClick={() => handleSave(f.code, f.defaultPriceVndKg)}
                  className="btn-secondary px-2.5 py-1 text-xs"
                >
                  Lưu
                </button>
                {custom != null && (
                  <button
                    type="button"
                    disabled={resetPrice.isPending}
                    onClick={() => {
                      setDrafts((d) => {
                        const copy = { ...d };
                        delete copy[f.code];
                        return copy;
                      });
                      resetPrice.mutate(f.code);
                    }}
                    className="text-xs text-gray-500 hover:underline px-1"
                  >
                    Mặc định
                  </button>
                )}
              </div>
            </li>
          );
        })}
      </ul>
    </div>
  );
}
