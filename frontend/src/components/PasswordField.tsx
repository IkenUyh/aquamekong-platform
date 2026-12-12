import React, { useState } from 'react';

/** Ô mật khẩu có nút Hiện/Ẩn, dùng chung cho Đăng nhập và Đăng ký */
export function PasswordField({ id, label, value, onChange, autoComplete }: {
  id: string;
  label: React.ReactNode;
  value: string;
  onChange: (e: React.ChangeEvent<HTMLInputElement>) => void;
  autoComplete: 'current-password' | 'new-password';
}) {
  const [shown, setShown] = useState(false);
  return (
    <div>
      <div className="flex items-baseline justify-between gap-3">
        <label htmlFor={id} className="field-label">{label}</label>
        {/* Tên cố định cho trình đọc màn hình, trạng thái qua aria-pressed; padding âm nới vùng bấm mà không đổi bố cục */}
        <button type="button" onClick={() => setShown((v) => !v)}
          className="-my-1 -mr-1 px-1 py-1 text-xs font-medium text-primary hover:underline"
          aria-label="Hiện mật khẩu" aria-controls={id} aria-pressed={shown}>
          {shown ? 'Ẩn' : 'Hiện'}
        </button>
      </div>
      <input id={id} name={id} type={shown ? 'text' : 'password'} autoComplete={autoComplete} required
        value={value} onChange={onChange} className="field" />
    </div>
  );
}
