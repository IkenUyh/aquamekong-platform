import React, { useState } from 'react';
import { Link } from 'react-router-dom';
import type { RecommendationDto } from '../api/recommendationApi';
import { splitFieldPrefix } from '../utils/actionPlan';

const PRIORITY: Record<RecommendationDto['priority'], { label: string; dot: string; text: string }> = {
  HIGH: { label: 'Ưu tiên cao', dot: 'bg-red-500', text: 'text-red-700' },
  MEDIUM: { label: 'Nên thực hiện', dot: 'bg-yellow-500', text: 'text-yellow-800' },
  LOW: { label: 'Tham khảo', dot: 'bg-gray-400', text: 'text-gray-500' },
};

/**
 * Danh sách khuyến nghị: chấm + nhãn mức ưu tiên (như StatusBadge), không viền trái, không icon. Khuyến nghị theo ruộng
 * in đậm tên ruộng, bấm để sang trang Ruộng của tôi. `limit`: chỉ hiện chừng ấy mục đầu (API xếp ưu tiên cao trước),
 * kèm nút xem tất cả, để danh sách dài không kéo giãn cả hàng bố cục.
 */
export function RecommendationList({ items, limit }: { items: RecommendationDto[]; limit?: number }) {
  const [expanded, setExpanded] = useState(false);
  if (items.length === 0) {
    return <p className="text-sm text-gray-500">Chưa có khuyến nghị.</p>;
  }
  const collapsible = limit != null && items.length > limit;
  const shown = collapsible && !expanded ? items.slice(0, limit) : items;
  return (
    <>
      <ul className="space-y-2">
        {shown.map((rec, i) => {
          const p = PRIORITY[rec.priority] ?? PRIORITY.LOW;
          const own = splitFieldPrefix(rec);
          return (
            <li key={i} className="bg-gray-50 rounded-md px-3 py-2">
              <p className={`flex items-center gap-1.5 text-xs font-medium ${p.text}`}><span className={`dot ${p.dot}`} />{p.label}</p>
              {own ? (
                <p className="text-sm text-gray-800 leading-snug num">
                  <Link to="/fields" className="font-medium text-gray-900 hover:underline">{own.field}</Link>: {own.text}
                </p>
              ) : (
                <p className="text-sm text-gray-800 leading-snug">{rec.message}</p>
              )}
            </li>
          );
        })}
      </ul>
      {collapsible && (
        <button type="button" onClick={() => setExpanded((v) => !v)} aria-expanded={expanded}
          className="mt-2 text-xs font-medium text-primary hover:underline">
          {expanded ? 'Thu gọn' : `Xem tất cả ${items.length} khuyến nghị`}
        </button>
      )}
    </>
  );
}
