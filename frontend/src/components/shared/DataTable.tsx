import React, { useMemo, useState } from 'react';
import { ArrowDown, ArrowUp, ArrowUpDown, ChevronLeft, ChevronRight } from 'lucide-react';

export interface Column<T> {
  key: string;
  header: string;
  render: (row: T) => React.ReactNode;
  width?: string;
  align?: 'left' | 'center' | 'right';
  /** Có thì bấm tiêu đề cột để sắp xếp theo giá trị này (null luôn xếp cuối) */
  sortValue?: (row: T) => string | number | null | undefined;
}

interface DataTableProps<T> {
  /** Toàn bộ dữ liệu — bảng tự chia trang */
  data: T[];
  columns: Column<T>[];
  keyExtractor: (item: T) => string | number;
  onRowClick?: (item: T) => void;
  selectedRowKey?: string | number | null;
  pageSize?: number;
  emptyText?: string;
  /** Có thì dưới md hiện mỗi dòng thành một thẻ (bảng nhiều cột bị cắt khuất trên điện thoại) */
  renderCard?: (row: T) => React.ReactNode;
  /** Nhãn cho nút bấm dòng/thẻ (trình đọc màn hình), vd. "Xem trạm X trên bản đồ" */
  rowLabel?: (row: T) => string;
}

type Sort = { key: string; dir: 'asc' | 'desc' };

const compareValues = (a: string | number | null | undefined, b: string | number | null | undefined) => {
  if (a == null && b == null) return 0;
  if (a == null) return 1;
  if (b == null) return -1;
  return typeof a === 'number' && typeof b === 'number' ? a - b : String(a).localeCompare(String(b), 'vi');
};

const MAX_PAGE_BUTTONS = 5;

const alignClass = (align?: Column<unknown>['align']) =>
  align === 'center' ? 'text-center' : align === 'right' ? 'text-right' : 'text-left';

export function DataTable<T>({
  data, columns, keyExtractor, onRowClick, selectedRowKey, pageSize = 10, emptyText = 'Không có dữ liệu', renderCard, rowLabel,
}: DataTableProps<T>) {
  const [requestedPage, setPage] = useState(1);
  const [sort, setSort] = useState<Sort | null>(null);
  const sortColumn = sort ? columns.find((c) => c.key === sort.key && c.sortValue) : undefined;
  const sorted = useMemo(() => {
    if (!sort || !sortColumn?.sortValue) return data;
    const value = sortColumn.sortValue;
    // null cuối cả khi xếp giảm dần
    return [...data].sort((a, b) => {
      const va = value(a);
      const vb = value(b);
      if (va == null || vb == null) return compareValues(va, vb);
      return sort.dir === 'asc' ? compareValues(va, vb) : compareValues(vb, va);
    });
  }, [data, sort, sortColumn]);
  const totalPages = Math.max(1, Math.ceil(data.length / pageSize));
  // Dữ liệu thay đổi (lọc, refetch) có thể làm trang hiện tại không còn tồn tại
  const page = Math.min(requestedPage, totalPages);
  const rows = sorted.slice((page - 1) * pageSize, page * pageSize);
  const sortable = columns.filter((c) => c.sortValue);

  const toggleSort = (key: string) => {
    setSort((prev) => (prev?.key === key ? { key, dir: prev.dir === 'asc' ? 'desc' : 'asc' } : { key, dir: 'asc' }));
    setPage(1);
  };

  // Cửa sổ tối đa 5 nút trang quanh trang hiện tại
  const firstButton = Math.max(1, Math.min(page - Math.floor(MAX_PAGE_BUTTONS / 2), totalPages - MAX_PAGE_BUTTONS + 1));
  const pageButtons = Array.from({ length: Math.min(MAX_PAGE_BUTTONS, totalPages) }, (_, i) => firstButton + i);

  return (
    <div className="flex flex-col h-full card overflow-hidden">
      {renderCard && (
        <div className="md:hidden flex-1 overflow-auto">
          {sortable.length > 0 && (
            <div className="flex items-center gap-2 border-b border-gray-200 bg-gray-50 px-3 py-2 text-xs text-gray-500">
              <label htmlFor="table-sort-mobile">Sắp xếp</label>
              <select
                id="table-sort-mobile"
                name="table-sort-mobile"
                className="field w-auto py-1 text-xs"
                value={sort ? `${sort.key}:${sort.dir}` : ''}
                onChange={(e) => {
                  const [key, dir] = e.target.value.split(':');
                  setSort(key ? { key, dir: dir as Sort['dir'] } : null);
                  setPage(1);
                }}
              >
                <option value="">Mặc định</option>
                {sortable.flatMap((c) => [
                  <option key={`${c.key}:asc`} value={`${c.key}:asc`}>{c.header} tăng dần</option>,
                  <option key={`${c.key}:desc`} value={`${c.key}:desc`}>{c.header} giảm dần</option>,
                ])}
              </select>
            </div>
          )}
          <ul className="divide-y divide-gray-100">
            {rows.map((row) => {
              const rowKey = keyExtractor(row);
              const isSelected = selectedRowKey === rowKey;
              return (
                <li key={rowKey} className={isSelected ? 'bg-primary-50' : ''}>
                  {onRowClick ? (
                    <button type="button" onClick={() => onRowClick(row)} aria-label={rowLabel?.(row)}
                      className="block w-full px-3 py-3 text-left hover:bg-primary-50">
                      {renderCard(row)}
                    </button>
                  ) : (
                    <div className="px-3 py-3">{renderCard(row)}</div>
                  )}
                </li>
              );
            })}
            {rows.length === 0 && <li className="px-4 py-8 text-center text-sm text-gray-400">{emptyText}</li>}
          </ul>
        </div>
      )}
      <div className={`flex-1 overflow-auto ${renderCard ? 'hidden md:block' : ''}`}>
        {/* < md: giữ nguyên độ rộng cột và cuộn ngang thay vì bóp chữ xuống từng dòng */}
        <table className="w-full min-w-max md:min-w-0 text-left text-sm text-gray-600">
          <thead className="bg-gray-50 border-b border-gray-200 sticky top-0 z-10 text-xs text-gray-500 font-semibold">
            <tr>
              {columns.map((col) => {
                const active = sort?.key === col.key;
                return (
                  <th key={col.key} className={`px-4 py-3 whitespace-nowrap ${alignClass(col.align)}`} style={{ width: col.width }}
                    aria-sort={active ? (sort.dir === 'asc' ? 'ascending' : 'descending') : undefined}>
                    {col.sortValue ? (
                      <button type="button" onClick={() => toggleSort(col.key)}
                        className={`inline-flex items-center gap-1 hover:text-gray-800 ${active ? 'text-gray-800' : ''}`}>
                        {col.header}
                        {active
                          ? (sort.dir === 'asc' ? <ArrowUp className="w-3 h-3" /> : <ArrowDown className="w-3 h-3" />)
                          : <ArrowUpDown className="w-3 h-3 opacity-40" />}
                      </button>
                    ) : col.header}
                  </th>
                );
              })}
            </tr>
          </thead>
          <tbody className="divide-y divide-gray-100">
            {rows.map((row) => {
              const rowKey = keyExtractor(row);
              const isSelected = selectedRowKey === rowKey;
              return (
                <tr
                  key={rowKey}
                  className={`hover:bg-primary-50 transition-colors ${onRowClick ? 'cursor-pointer' : ''} ${isSelected ? 'bg-primary-50' : ''}`}
                  onClick={() => onRowClick?.(row)}
                  // Bàn phím: Tab tới dòng rồi Enter, như bấm chuột
                  tabIndex={onRowClick ? 0 : undefined}
                  onKeyDown={onRowClick ? (e) => { if (e.key === 'Enter' || e.key === ' ') { e.preventDefault(); onRowClick(row); } } : undefined}
                >
                  {columns.map((col) => (
                    <td key={col.key} className={`px-4 py-3 whitespace-nowrap md:whitespace-normal ${alignClass(col.align)}`}>
                      {col.render(row)}
                    </td>
                  ))}
                </tr>
              );
            })}
            {rows.length === 0 && (
              <tr>
                <td colSpan={columns.length} className="px-4 py-8 text-center text-gray-400">
                  {emptyText}
                </td>
              </tr>
            )}
          </tbody>
        </table>
      </div>

      {/* Pagination */}
      <div className="border-t border-gray-200 px-4 py-3 flex items-center justify-between bg-gray-50">
        <div className="text-xs text-gray-500">
          {data.length === 0 ? (
            '0 kết quả'
          ) : (
            <>
              Hiển thị <span className="font-medium">{(page - 1) * pageSize + 1} - {Math.min(page * pageSize, data.length)}</span> trong{' '}
              <span className="font-medium">{data.length}</span> kết quả
            </>
          )}
        </div>
        <div className="flex items-center gap-1">
          <button
            aria-label="Trang trước"
            disabled={page === 1}
            onClick={() => setPage(page - 1)}
            className="p-1 rounded text-gray-500 hover:bg-gray-200 disabled:opacity-50"
          >
            <ChevronLeft className="w-4 h-4" />
          </button>

          <div className="flex gap-1">
            {pageButtons.map((p) => (
              <button
                key={p}
                onClick={() => setPage(p)}
                aria-current={page === p ? 'page' : undefined}
                className={`w-7 h-7 rounded text-xs font-medium flex items-center justify-center
                  ${page === p ? 'bg-primary-500 text-white' : 'text-gray-600 hover:bg-gray-200'}`}
              >
                {p}
              </button>
            ))}
          </div>

          <button
            aria-label="Trang sau"
            disabled={page >= totalPages}
            onClick={() => setPage(page + 1)}
            className="p-1 rounded text-gray-500 hover:bg-gray-200 disabled:opacity-50"
          >
            <ChevronRight className="w-4 h-4" />
          </button>
        </div>
      </div>
    </div>
  );
}
