import React, { useEffect, useState } from 'react';
import { Copy, ExternalLink, Link2, RefreshCw, Trash2 } from 'lucide-react';
import type { ShareStatusDto } from '../../api/bulletinApi';
import { apiErrorMessage } from '../../api/client';
import { useCreateBulletinShare, useRevokeBulletinShare, useUpdateBulletinShare } from '../../hooks/useBulletin';
import { clearSavedShareUrl, copyText, readSavedShareUrl, saveCreatedShareUrl } from '../../utils/bulletinShare';
import { BIG_BUTTON } from '../../utils/farmerMode';

/**
 * Khối quản lý link chia sẻ chỉ đọc của chủ tài khoản trên /ban-tin.
 * Token chỉ trả về 1 lần lúc tạo; giữ URL trong sessionStorage của phiên hiện tại để copy/gắn vào ảnh.
 */
export function ShareControlPanel({
  shareStatus,
  showFieldNames,
  onToggleShowFieldNames,
  shareUrl,
  onShareUrlChange,
}: {
  shareStatus: ShareStatusDto | undefined;
  showFieldNames: boolean;
  onToggleShowFieldNames: (next: boolean) => void;
  shareUrl: string | null;
  onShareUrlChange: (url: string | null) => void;
}) {
  const createShare = useCreateBulletinShare();
  const updateShare = useUpdateBulletinShare();
  const revokeShare = useRevokeBulletinShare();

  const [title, setTitle] = useState('');
  const [feedback, setFeedback] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    if (shareStatus?.title != null) {
      setTitle(shareStatus.title);
    } else if (shareStatus && !shareStatus.active) {
      setTitle('');
    }
  }, [shareStatus]);

  useEffect(() => {
    if (!shareStatus) return;
    if (shareStatus.active) {
      const saved = readSavedShareUrl(shareStatus.id);
      if (saved) onShareUrlChange(saved);
    } else {
      clearSavedShareUrl();
      onShareUrlChange(null);
    }
  }, [shareStatus, onShareUrlChange]);

  const busy = createShare.isPending || updateShare.isPending || revokeShare.isPending;

  const handleCreate = async () => {
    setError(null);
    setFeedback(null);
    try {
      const created = await createShare.mutateAsync({
        title: title.trim() || null,
        showFieldNames,
      });
      const url = saveCreatedShareUrl(created.id, created.token);
      onShareUrlChange(url);
      const copied = await copyText(url);
      setFeedback(copied
        ? 'Đã tạo link chia sẻ mới và sao chép vào bộ nhớ tạm.'
        : 'Đã tạo link chia sẻ mới.');
    } catch (err) {
      setError(apiErrorMessage(err, 'Không tạo được link chia sẻ.'));
    }
  };

  const handleSaveSettings = async (nextShowFieldNames: boolean) => {
    if (!shareStatus?.active) return;
    setError(null);
    setFeedback(null);
    try {
      await updateShare.mutateAsync({
        title: title.trim() || '',
        showFieldNames: nextShowFieldNames,
      });
      setFeedback('Đã lưu tuỳ chọn cho link chia sẻ.');
    } catch (err) {
      setError(apiErrorMessage(err, 'Không lưu được tuỳ chọn link chia sẻ.'));
    }
  };

  const handleRevoke = async () => {
    setError(null);
    setFeedback(null);
    try {
      await revokeShare.mutateAsync();
      clearSavedShareUrl();
      onShareUrlChange(null);
      setFeedback('Đã thu hồi link chia sẻ. Ai mở link cũ sẽ thấy thông báo đã thu hồi.');
    } catch (err) {
      setError(apiErrorMessage(err, 'Không thu hồi được link chia sẻ.'));
    }
  };

  const handleCopy = async () => {
    if (!shareUrl) return;
    const ok = await copyText(shareUrl);
    setFeedback(ok ? 'Đã sao chép link chia sẻ.' : 'Không sao chép tự động được, hãy chọn và chép thủ công.');
  };

  return (
    <section className="rounded-2xl border-2 border-gray-300 bg-white p-5 space-y-4">
      <div className="space-y-1">
        <h2 className="text-xl font-bold text-gray-900">Chia sẻ cho nông dân trong vùng</h2>
        <p className="text-lg text-gray-700">
          Link mở được không cần đăng nhập, chỉ hiện tên trạm, cây trồng và ngưỡng mặn. Không hiện tên đăng nhập,
          email hay vị trí ruộng.
        </p>
      </div>

      <div className="space-y-2">
        <label htmlFor="bulletin-title" className="block text-lg font-semibold text-gray-800">
          Tên bản tin (tuỳ chọn)
        </label>
        <input
          id="bulletin-title"
          type="text"
          maxLength={100}
          value={title}
          onChange={(e) => setTitle(e.target.value)}
          placeholder="Ví dụ: Bản tin vùng nguyên liệu Gò Quao"
          className="min-h-12 w-full rounded-xl border-2 border-gray-300 bg-white px-4 py-2 text-lg text-gray-900 placeholder:text-gray-400 focus:border-primary focus:outline-none"
        />
      </div>

      <label className="flex min-h-12 cursor-pointer items-center gap-3 rounded-xl border-2 border-gray-200 px-4 py-3 text-lg text-gray-900">
        <input
          type="checkbox"
          checked={showFieldNames}
          onChange={(e) => {
            const next = e.target.checked;
            onToggleShowFieldNames(next);
            if (shareStatus?.active) {
              void handleSaveSettings(next);
            }
          }}
          className="h-6 w-6 shrink-0"
        />
        <span>Hiện tên ruộng trên bản tin và ảnh xuất ra</span>
      </label>

      {!shareStatus?.active ? (
        <button
          type="button"
          disabled={busy}
          onClick={() => void handleCreate()}
          className={`${BIG_BUTTON} inline-flex w-full items-center justify-center gap-2 bg-primary text-white hover:bg-primary-700 disabled:opacity-60`}
        >
          <Link2 className="h-6 w-6 shrink-0" aria-hidden="true" />
          {createShare.isPending ? 'Đang tạo link...' : 'Tạo link chia sẻ chỉ đọc'}
        </button>
      ) : (
        <div className="space-y-3">
          {shareUrl ? (
            <div className="rounded-xl border-2 border-primary-200 bg-primary-50 p-4 space-y-3">
              <p className="text-lg font-semibold text-primary">Link đang bật:</p>
              <p className="break-all text-lg text-gray-900 select-all">{shareUrl}</p>
              <div className="grid gap-3 sm:grid-cols-2">
                <button
                  type="button"
                  onClick={() => void handleCopy()}
                  className={`${BIG_BUTTON} inline-flex items-center justify-center gap-2 bg-primary text-white hover:bg-primary-700`}
                >
                  <Copy className="h-5 w-5 shrink-0" aria-hidden="true" />
                  Sao chép link
                </button>
                <a
                  href={shareUrl}
                  target="_blank"
                  rel="noopener noreferrer"
                  className={`${BIG_BUTTON} inline-flex items-center justify-center gap-2 border-2 border-primary bg-white text-primary hover:bg-primary-50`}
                >
                  <ExternalLink className="h-5 w-5 shrink-0" aria-hidden="true" />
                  Mở thử link
                </a>
              </div>
            </div>
          ) : (
            <p className="rounded-xl border-2 border-gray-200 bg-gray-50 px-4 py-3 text-lg text-gray-700">
              Link chia sẻ đang bật. Vì bảo mật nên không hiện lại đường dẫn cũ sau khi đóng tab; bấm &quot;Tạo link
              mới&quot; nếu cần lấy link khác.
            </p>
          )}

          <div className="grid gap-3 sm:grid-cols-2">
            <button
              type="button"
              disabled={busy}
              onClick={() => void handleSaveSettings(showFieldNames)}
              className={`${BIG_BUTTON} border-2 border-gray-300 bg-white text-gray-900 hover:bg-gray-50 disabled:opacity-60`}
            >
              Lưu tên bản tin
            </button>
            <button
              type="button"
              disabled={busy}
              onClick={() => void handleCreate()}
              className={`${BIG_BUTTON} inline-flex items-center justify-center gap-2 border-2 border-primary bg-white text-primary hover:bg-primary-50 disabled:opacity-60`}
            >
              <RefreshCw className="h-5 w-5 shrink-0" aria-hidden="true" />
              Tạo link mới
            </button>
          </div>

          <button
            type="button"
            disabled={busy}
            onClick={() => void handleRevoke()}
            className={`${BIG_BUTTON} inline-flex w-full items-center justify-center gap-2 border-2 border-red-300 bg-white text-red-800 hover:bg-red-50 disabled:opacity-60`}
          >
            <Trash2 className="h-5 w-5 shrink-0" aria-hidden="true" />
            Thu hồi link chia sẻ
          </button>
        </div>
      )}

      {feedback && (
        <p role="status" className="rounded-xl border-2 border-green-300 bg-green-50 px-4 py-3 text-lg text-green-900">
          {feedback}
        </p>
      )}
      {error && (
        <p role="alert" className="rounded-xl border-2 border-red-300 bg-red-50 px-4 py-3 text-lg text-red-900">
          {error}
        </p>
      )}
    </section>
  );
}
