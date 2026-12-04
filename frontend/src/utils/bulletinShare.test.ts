import { describe, expect, it, vi } from 'vitest';
import { buildPublicBulletinUrl, canShareImageFile, shareOrDownloadBulletinImage } from './bulletinShare';

describe('bulletinShare', () => {
  it('dựng link công khai /ban-tin/{token}', () => {
    expect(buildPublicBulletinUrl('tok_123', 'https://example.com/')).toBe('https://example.com/ban-tin/tok_123');
  });

  it('dùng Web Share API khi trình duyệt hỗ trợ chia sẻ file', async () => {
    const share = vi.fn().mockResolvedValue(undefined);
    const canShare = vi.fn().mockReturnValue(true);
    const downloadFile = vi.fn();

    expect(canShareImageFile({ share, canShare })).toBe(true);
    const outcome = await shareOrDownloadBulletinImage(
      new Blob(['png'], { type: 'image/png' }),
      'ban-tin.png',
      'Bản tin HTX',
      'Tóm tắt 7 ngày',
      { nativeApp: false, nav: { share, canShare }, downloadFile },
    );

    expect(outcome).toBe('shared');
    expect(share).toHaveBeenCalledTimes(1);
    expect(downloadFile).not.toHaveBeenCalled();
  });

  it('không tải về nếu người dùng tự huỷ hộp thoại chia sẻ', async () => {
    const abort = Object.assign(new Error('cancelled'), { name: 'AbortError' });
    const share = vi.fn().mockRejectedValue(abort);
    const canShare = vi.fn().mockReturnValue(true);
    const downloadFile = vi.fn();

    const outcome = await shareOrDownloadBulletinImage(
      new Blob(['png'], { type: 'image/png' }),
      'ban-tin.png',
      'Bản tin HTX',
      'Tóm tắt 7 ngày',
      { nativeApp: false, nav: { share, canShare }, downloadFile },
    );

    expect(outcome).toBe('cancelled');
    expect(downloadFile).not.toHaveBeenCalled();
  });

  it('tải ảnh về máy trên web khi không hỗ trợ Web Share file', async () => {
    const downloadFile = vi.fn();
    const outcome = await shareOrDownloadBulletinImage(
      new Blob(['png'], { type: 'image/png' }),
      'ban-tin.png',
      'Bản tin HTX',
      'Tóm tắt 7 ngày',
      { nativeApp: false, nav: undefined, downloadFile },
    );

    expect(outcome).toBe('downloaded');
    expect(downloadFile).toHaveBeenCalledWith(expect.any(Blob), 'ban-tin.png');
  });

  it('trả unsupported-native trong app Capacitor khi không chia sẻ file được', async () => {
    const downloadFile = vi.fn();
    const outcome = await shareOrDownloadBulletinImage(
      new Blob(['png'], { type: 'image/png' }),
      'ban-tin.png',
      'Bản tin HTX',
      'Tóm tắt 7 ngày',
      { nativeApp: true, nav: undefined, downloadFile },
    );

    expect(outcome).toBe('unsupported-native');
    expect(downloadFile).not.toHaveBeenCalled();
  });
});
