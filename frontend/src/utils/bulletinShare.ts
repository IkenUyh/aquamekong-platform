import { isNativeApp } from '../platform';

const SESSION_KEY = 'aquamekong:bulletin-share';

interface StoredShare {
  shareId: number;
  url: string;
}

export function buildPublicBulletinUrl(token: string, origin?: string): string {
  const base = origin ?? (typeof window !== 'undefined' ? window.location.origin : '');
  return `${base.replace(/\/$/, '')}/ban-tin/${encodeURIComponent(token)}`;
}

export function saveCreatedShareUrl(shareId: number, token: string, origin?: string): string {
  const url = buildPublicBulletinUrl(token, origin);
  try {
    globalThis.sessionStorage?.setItem(SESSION_KEY, JSON.stringify({ shareId, url } satisfies StoredShare));
  } catch {
    // Bỏ qua khi trình duyệt chặn sessionStorage
  }
  return url;
}

export function readSavedShareUrl(shareId: number | null | undefined): string | null {
  if (!shareId) return null;
  try {
    const raw = globalThis.sessionStorage?.getItem(SESSION_KEY);
    if (!raw) return null;
    const parsed = JSON.parse(raw) as Partial<StoredShare>;
    return parsed.shareId === shareId && typeof parsed.url === 'string' ? parsed.url : null;
  } catch {
    return null;
  }
}

export function clearSavedShareUrl(): void {
  try {
    globalThis.sessionStorage?.removeItem(SESSION_KEY);
  } catch {
    // Bỏ qua khi trình duyệt chặn sessionStorage
  }
}

export type ShareImageOutcome = 'shared' | 'downloaded' | 'cancelled' | 'unsupported-native';

export interface ShareImageOptions {
  nativeApp?: boolean;
  nav?: Pick<Navigator, 'share' | 'canShare'>;
  downloadFile?: (blob: Blob, filename: string) => void;
}

export function canShareImageFile(nav: Pick<Navigator, 'share' | 'canShare'> | undefined = typeof navigator !== 'undefined' ? navigator : undefined): boolean {
  if (!nav || typeof nav.share !== 'function' || typeof nav.canShare !== 'function' || typeof File === 'undefined') {
    return false;
  }
  try {
    const probe = new File(['x'], 'ban-tin.png', { type: 'image/png' });
    return nav.canShare({ files: [probe] });
  } catch {
    return false;
  }
}

function triggerBrowserDownload(blob: Blob, filename: string): void {
  const url = URL.createObjectURL(blob);
  const anchor = document.createElement('a');
  anchor.href = url;
  anchor.download = filename;
  anchor.style.display = 'none';
  document.body.appendChild(anchor);
  anchor.click();
  document.body.removeChild(anchor);
  window.setTimeout(() => URL.revokeObjectURL(url), 1000);
}

/**
 * Chia sẻ ảnh qua Web Share API nếu trình duyệt hỗ trợ gửi file; nếu không thì tải ảnh về (web) hoặc trả
 * 'unsupported-native' trong app Android (Capacitor) để UI hiện dòng nhắc mở trình duyệt như nút "Đọc to".
 */
export async function shareOrDownloadBulletinImage(
  blob: Blob,
  filename: string,
  title: string,
  text: string,
  options: ShareImageOptions = {},
): Promise<ShareImageOutcome> {
  const nav = options.nav ?? (typeof navigator !== 'undefined' ? navigator : undefined);
  const native = options.nativeApp ?? isNativeApp;

  if (canShareImageFile(nav) && nav?.share) {
    try {
      const file = new File([blob], filename, { type: 'image/png' });
      await nav.share({ files: [file], title, text });
      return 'shared';
    } catch (err) {
      if (err instanceof DOMException && err.name === 'AbortError') {
        return 'cancelled';
      }
      if (err && typeof err === 'object' && 'name' in err && (err as { name?: string }).name === 'AbortError') {
        return 'cancelled';
      }
      // Một số WebView khai báo canShare=true nhưng ném NotAllowedError/TypeError khi share file
      if (native) return 'unsupported-native';
    }
  }

  if (native) {
    return 'unsupported-native';
  }

  const download = options.downloadFile ?? triggerBrowserDownload;
  download(blob, filename);
  return 'downloaded';
}

export async function copyText(value: string): Promise<boolean> {
  try {
    if (navigator.clipboard?.writeText) {
      await navigator.clipboard.writeText(value);
      return true;
    }
  } catch {
    // Thử fallback execCommand bên dưới
  }
  try {
    const area = document.createElement('textarea');
    area.value = value;
    area.setAttribute('readonly', '');
    area.style.position = 'fixed';
    area.style.opacity = '0';
    document.body.appendChild(area);
    area.select();
    const ok = document.execCommand('copy');
    document.body.removeChild(area);
    return ok;
  } catch {
    return false;
  }
}
