import React, { useState } from 'react';
import { Link } from 'react-router-dom';
import { RefreshCw } from 'lucide-react';
import { apiErrorMessage } from '../api/client';
import { BulletinView } from '../components/bulletin/BulletinView';
import { ShareControlPanel } from '../components/bulletin/ShareControlPanel';
import { ZaloMessageCard } from '../components/bulletin/ZaloMessageCard';
import { Logo } from '../components/Logo';
import { useBulletinShareStatus, useMyBulletin } from '../hooks/useBulletin';
import { useAuth } from '../contexts/AuthContext';
import { BIG_BUTTON } from '../utils/farmerMode';

/**
 * Trang bản tin HTX (/ban-tin): tổng hợp 7 ngày từ station_watches của tài khoản đang đăng nhập,
 * xuất ảnh PNG dọc gửi nhóm Zalo và quản lý link chia sẻ chỉ đọc.
 * Phong cách chế độ Nông dân: chữ tối thiểu 18px, nút cao tối thiểu 48px, không biểu đồ, không bản đồ.
 */
export function BulletinPage() {
  const shareStatusQuery = useBulletinShareStatus();
  const [showFieldNamesOverride, setShowFieldNamesOverride] = useState<boolean | undefined>(undefined);
  const [shareUrl, setShareUrl] = useState<string | null>(null);

  const effectiveShowFieldNames = showFieldNamesOverride ?? shareStatusQuery.data?.showFieldNames;
  const bulletinQuery = useMyBulletin(true, effectiveShowFieldNames);
  const bulletin = bulletinQuery.data;
  // Tên đầu tin nhắn Zalo: tên đầy đủ của tài khoản (doanh nghiệp, HTX), không có thì tên đăng nhập
  const { user } = useAuth();
  const sender = user?.fullName?.trim() || user?.username;

  const emptySlot = (
    <div className="rounded-2xl border-2 border-gray-300 bg-white p-5 space-y-4">
      <p className="text-lg text-gray-800">
        Chưa có trạm theo dõi nào. Hãy chọn trạm ở mục Tài khoản hoặc khai hồ sơ ruộng để lập bản tin 7 ngày.
      </p>
      <div className="grid gap-3 sm:grid-cols-2">
        <Link
          to="/account"
          className={`${BIG_BUTTON} inline-flex items-center justify-center bg-primary text-white hover:bg-primary-700`}
        >
          Chọn trạm theo dõi
        </Link>
        <Link
          to="/fields"
          className={`${BIG_BUTTON} inline-flex items-center justify-center border-2 border-primary bg-white text-primary hover:bg-primary-50`}
        >
          Khai hồ sơ ruộng
        </Link>
      </div>
    </div>
  );

  return (
    <div className="flex h-dvh flex-col bg-gray-50 text-lg text-gray-900">
      <header className="flex min-h-16 shrink-0 items-center justify-between gap-2 bg-primary px-4 py-2">
        <Logo tone="light" textClassName="hidden min-[400px]:inline" />
        <div className="flex items-center gap-2">
          <Link
            to="/account"
            className={`${BIG_BUTTON} inline-flex items-center border-2 border-white/60 text-white hover:bg-white/10`}
          >
            Tài khoản
          </Link>
          <Link
            to="/"
            className={`${BIG_BUTTON} inline-flex items-center border-2 border-white/60 text-white hover:bg-white/10`}
          >
            Trang chủ
          </Link>
        </div>
      </header>

      <main className="flex-1 overflow-y-auto">
        <div className="mx-auto w-full max-w-2xl space-y-6 px-4 py-5 pb-[calc(1.5rem+env(safe-area-inset-bottom))]">
          <ShareControlPanel
            shareStatus={shareStatusQuery.data}
            showFieldNames={Boolean(effectiveShowFieldNames)}
            onToggleShowFieldNames={(next) => setShowFieldNamesOverride(next)}
            shareUrl={shareUrl}
            onShareUrlChange={setShareUrl}
          />

          {bulletinQuery.isLoading ? (
            <p role="status" className="rounded-2xl border-2 border-gray-300 bg-white p-5 text-lg text-gray-700">
              Đang tổng hợp bản tin 7 ngày...
            </p>
          ) : bulletinQuery.error || !bulletin ? (
            <div className="rounded-2xl border-2 border-red-300 bg-red-50 p-5 space-y-4">
              <p className="text-lg text-red-900">
                Chưa tải được bản tin: {apiErrorMessage(bulletinQuery.error, 'mất kết nối tới máy chủ.')}
              </p>
              <button
                type="button"
                onClick={() => void bulletinQuery.refetch()}
                className={`${BIG_BUTTON} inline-flex items-center gap-2 bg-primary text-white hover:bg-primary-700`}
              >
                <RefreshCw className="h-5 w-5" aria-hidden="true" />
                Thử lại
              </button>
            </div>
          ) : (
            <>
              <BulletinView bulletin={bulletin} shareUrl={shareUrl} emptySlot={emptySlot} />
              <ZaloMessageCard bulletin={bulletin} sender={sender} shareUrl={shareUrl} />
            </>
          )}
        </div>
      </main>
    </div>
  );
}
