import React, { useState } from 'react';
import { Copy } from 'lucide-react';
import type { BulletinDto } from '../../api/bulletinApi';
import { copyText } from '../../utils/bulletinShare';
import { BIG_BUTTON } from '../../utils/farmerMode';
import { zaloMessage } from '../../utils/zaloMessage';

/**
 * Tin nhắn chữ gửi nhóm Zalo, tên người gửi ở đầu. Bản mô phỏng: app chưa gửi Zalo tự động (chưa có Zalo OA),
 * người dùng sao chép rồi dán vào nhóm. Chỉ ở trang của chủ tài khoản, không ở link công khai.
 */
export function ZaloMessageCard({ bulletin, sender, shareUrl }: {
  bulletin: BulletinDto;
  sender: string | null | undefined;
  shareUrl?: string | null;
}) {
  const [feedback, setFeedback] = useState<string | null>(null);
  if (bulletin.stations.length === 0) return null;
  const text = zaloMessage(bulletin, sender, shareUrl);

  const copy = async () => {
    const ok = await copyText(text);
    setFeedback(ok ? 'Đã sao chép tin nhắn, dán vào nhóm Zalo.' : 'Không sao chép tự động được, hãy chọn và chép thủ công.');
  };

  return (
    <section className="rounded-2xl border-2 border-gray-300 bg-white p-5 space-y-4" aria-labelledby="zalo-message-title">
      <div className="space-y-1">
        <div className="flex flex-wrap items-center gap-2">
          <h2 id="zalo-message-title" className="text-xl font-bold text-gray-900">Tin nhắn gửi nhóm Zalo</h2>
          <span className="rounded-full border border-gray-300 bg-gray-50 px-3 py-0.5 text-base text-gray-700">Bản mô phỏng</span>
        </div>
        <p className="text-lg text-gray-700">
          App chưa tự gửi Zalo. Bấm sao chép rồi dán vào nhóm Zalo của nông dân trong vùng.
        </p>
      </div>
      <p className="whitespace-pre-wrap break-words rounded-xl bg-gray-50 p-4 text-lg text-gray-900">{text}</p>
      <button
        type="button"
        onClick={() => void copy()}
        className={`${BIG_BUTTON} inline-flex w-full items-center justify-center gap-2 bg-primary text-white hover:bg-primary-700`}
      >
        <Copy className="h-5 w-5" aria-hidden="true" />
        Sao chép tin nhắn
      </button>
      {feedback && <p role="status" className="text-lg text-gray-700">{feedback}</p>}
    </section>
  );
}
