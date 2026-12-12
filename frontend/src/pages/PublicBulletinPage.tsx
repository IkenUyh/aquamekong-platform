import React from 'react';
import { isAxiosError } from 'axios';
import { Link, useParams } from 'react-router-dom';
import { RefreshCw } from 'lucide-react';
import { apiErrorMessage } from '../api/client';
import { BulletinView } from '../components/bulletin/BulletinView';
import { Disclaimer } from '../components/Disclaimer';
import { Logo } from '../components/Logo';
import { usePublicBulletin } from '../hooks/useBulletin';
import { BIG_BUTTON } from '../utils/farmerMode';

/**
 * Trang bản tin công khai chỉ đọc (/ban-tin/:token): mở được không cần đăng nhập, tính từ các theo dõi hiện tại
 * của chủ tài khoản và ghi giờ cập nhật. Không có Navbar/BottomNav; chữ >= 18px, nút >= 48px.
 */
export function PublicBulletinPage() {
  const { token } = useParams<{ token: string }>();
  const query = usePublicBulletin(token);

  const status = isAxiosError(query.error) ? query.error.response?.status : undefined;
  const shareUrl = typeof window !== 'undefined' ? window.location.href : null;

  return (
    <div className="flex h-dvh flex-col bg-gray-50 text-lg text-gray-900">
      <header className="flex min-h-16 shrink-0 items-center justify-between gap-2 bg-primary px-4 py-2">
        <Logo tone="light" textClassName="hidden min-[400px]:inline" />
        <Link
          to="/nong-dan"
          className={`${BIG_BUTTON} inline-flex items-center border-2 border-white/60 text-white hover:bg-white/10`}
        >
          Tra theo trạm
        </Link>
      </header>

      <main className="flex-1 overflow-y-auto">
        <div className="mx-auto w-full max-w-2xl space-y-6 px-4 py-5 pb-[calc(1.5rem+env(safe-area-inset-bottom))]">
          {query.isLoading ? (
            <p role="status" className="rounded-2xl border-2 border-gray-300 bg-white p-5 text-lg text-gray-700">
              Đang tải bản tin mới nhất...
            </p>
          ) : status === 410 ? (
            <section className="rounded-2xl border-2 border-yellow-500 bg-yellow-50 p-5 space-y-4">
              <h1 className="text-2xl font-bold text-yellow-900">Link bản tin này đã bị thu hồi</h1>
              <p className="text-lg text-gray-900">
                Người chia sẻ đã tắt hoặc thay bằng link mới. Hãy liên hệ đơn vị đã gửi link để nhận link mới nhất, hoặc tự
                tra theo trạm gần bạn.
              </p>
              <Link
                to="/nong-dan"
                className={`${BIG_BUTTON} inline-flex items-center justify-center bg-primary text-white hover:bg-primary-700`}
              >
                Mở tra cứu nhanh
              </Link>
              <Disclaimer large />
            </section>
          ) : status === 404 || !token ? (
            <section className="rounded-2xl border-2 border-gray-300 bg-white p-5 space-y-4">
              <h1 className="text-2xl font-bold text-gray-900">Không tìm thấy bản tin</h1>
              <p className="text-lg text-gray-700">
                Link chia sẻ không đúng hoặc đã hết hiệu lực. Bạn có thể kiểm tra lại đường dẫn hoặc tra cứu nhanh theo
                trạm gần nhà.
              </p>
              <Link
                to="/nong-dan"
                className={`${BIG_BUTTON} inline-flex items-center justify-center bg-primary text-white hover:bg-primary-700`}
              >
                Mở tra cứu nhanh
              </Link>
              <Disclaimer large />
            </section>
          ) : query.error || !query.data ? (
            <section className="rounded-2xl border-2 border-red-300 bg-red-50 p-5 space-y-4">
              <h1 className="text-2xl font-bold text-red-900">Chưa tải được bản tin</h1>
              <p className="text-lg text-red-900">
                {apiErrorMessage(query.error, 'Mất kết nối tới máy chủ, vui lòng thử lại.')}
              </p>
              <button
                type="button"
                onClick={() => void query.refetch()}
                className={`${BIG_BUTTON} inline-flex items-center gap-2 bg-primary text-white hover:bg-primary-700`}
              >
                <RefreshCw className="h-5 w-5" aria-hidden="true" />
                Thử lại
              </button>
              <Disclaimer large />
            </section>
          ) : (
            <BulletinView bulletin={query.data} shareUrl={shareUrl} />
          )}
        </div>
      </main>
    </div>
  );
}
