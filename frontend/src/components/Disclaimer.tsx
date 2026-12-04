import React from 'react';

export const DISCLAIMER_TEXT =
  'Dữ liệu chỉ mang tính chất tham khảo. Dự báo, mức "có thể lên tới" và khuyến nghị là ước tính của mô hình AquaMekong, không phải bản tin chính thức của cơ quan quản lý. Hãy đối chiếu với thông báo của địa phương trước khi lấy hoặc trữ nước.';

/**
 * Hệ thống chỉ hỗ trợ ra quyết định (Charter, Out of Scope): dự báo, mức "có thể lên tới" và khuyến nghị là ước
 * tính của mô hình. Đặt ở mọi chỗ đưa ra dự báo, cảnh báo hoặc khuyến nghị, kể cả trong app (cùng bản build).
 */
export function Disclaimer({ className = '', large = false }: { className?: string; large?: boolean }) {
  return (
    <p role="note" className={`${large ? 'text-lg text-gray-700' : 'text-xs text-gray-500'} ${className}`}>
      {DISCLAIMER_TEXT}
    </p>
  );
}
