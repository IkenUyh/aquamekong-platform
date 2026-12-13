import {
  Bell, Code2, FileBarChart, FileText, History, LayoutDashboard, Map as MapIcon, RadioTower, Settings, Sprout, TrendingUp, type LucideIcon,
} from 'lucide-react';

export interface NavItem {
  label: string;
  /** Nhãn ngắn khi thanh trên không đủ chỗ cho nhãn đầy đủ (xem fitNav), và thanh tab dưới trên điện thoại */
  short: string;
  path: string;
  icon: LucideIcon;
  roles?: string[];
  /** Có tab riêng ở thanh dưới trên điện thoại, còn lại nằm trong "Thêm" */
  primary?: boolean;
  /** Trang cho cán bộ / người xem số liệu sâu: ẩn khi bật chế độ Nông dân */
  expert?: boolean;
}

export const NAV_ITEMS: NavItem[] = [
  { label: 'Tổng quan',      short: 'Tổng quan', path: '/',         icon: LayoutDashboard, primary: true },
  // Dữ liệu ruộng dùng chung, không cần đăng nhập
  { label: 'Ruộng của tôi',  short: 'Ruộng',     path: '/fields',   icon: Sprout,          primary: true },
  { label: 'Bản đồ độ mặn',  short: 'Bản đồ',    path: '/map',      icon: MapIcon,         primary: true },
  { label: 'Trạm quan trắc', short: 'Trạm',      path: '/stations', icon: RadioTower },
  { label: 'Dự báo',         short: 'Dự báo',    path: '/forecast', icon: TrendingUp,      primary: true },
  { label: 'Cảnh báo',       short: 'Cảnh báo',  path: '/alerts',   icon: Bell,            primary: true },
  { label: 'Báo cáo',        short: 'Báo cáo',   path: '/reports',  icon: FileBarChart,    expert: true },
  { label: 'Phát lại',       short: 'Phát lại',  path: '/replay',   icon: History,         expert: true },
  { label: 'Nhà phát triển', short: 'API',       path: '/developers', icon: Code2,         expert: true },
  { label: 'Bản tin vùng nguyên liệu', short: 'Bản tin',   path: '/ban-tin',  icon: FileText, roles: ['ROLE_USER', 'ROLE_OPERATOR', 'ROLE_ADMIN'] },
  { label: 'Quản trị',       short: 'Quản trị',  path: '/admin',    icon: Settings, roles: ['ROLE_OPERATOR', 'ROLE_ADMIN'], expert: true },
];

/** Trang hiện trên thanh điều hướng: đủ vai trò, và bỏ trang chuyên sâu khi bật chế độ Nông dân */
export function visibleNavItems(
  items: NavItem[], hasRole: (...roles: string[]) => boolean, farmerMode: boolean,
): NavItem[] {
  return items.filter((item) => (!item.roles || hasRole(...item.roles)) && !(farmerMode && item.expert));
}

export interface NavFit {
  labels: 'full' | 'short';
  /** Số tab đầu hiện trên thanh, các tab sau nằm trong menu "Thêm" */
  inline: number;
}

/**
 * Chọn cách hiện các tab trong khoảng `available` px: đủ chỗ thì nhãn đầy đủ, không thì nhãn ngắn, vẫn không đủ thì
 * nhãn ngắn cho các tab đầu và gom phần còn lại vào "Thêm" (rộng `more`). Độ rộng mỗi tab đã gồm khoảng cách giữa tab.
 * Số tab đổi theo vai trò và chế độ Nông dân, và chữ to lên khi trình duyệt zoom, nên phải đo chứ không dựa vào breakpoint.
 */
export function fitNav(available: number, full: number[], short: number[], more: number): NavFit {
  const sum = (widths: number[]) => widths.reduce((a, b) => a + b, 0);
  if (sum(full) <= available) return { labels: 'full', inline: full.length };
  if (sum(short) <= available) return { labels: 'short', inline: short.length };
  let used = more;
  let inline = 0;
  while (inline < short.length && used + short[inline] <= available) used += short[inline++];
  return { labels: 'short', inline };
}

/** 2 chữ cái đầu của tên, dùng làm avatar */
export const initials = (name: string) =>
  name.trim().split(/\s+/).slice(-2).map((w) => w[0]?.toUpperCase() ?? '').join('');

export const ROLE_LABELS: Record<string, string> = {
  ROLE_ADMIN: 'Quản trị',
  ROLE_OPERATOR: 'Vận hành',
  ROLE_USER: 'Người dùng',
};

const ROLE_RANK = ['ROLE_ADMIN', 'ROLE_OPERATOR', 'ROLE_USER'];

/** Vai trò cao nhất của tài khoản: tài khoản vừa là người dùng vừa là quản trị chỉ ghi "Quản trị" */
export function topRoleLabel(roles?: string[]): string | undefined {
  if (!roles?.length) return undefined;
  const top = ROLE_RANK.find((r) => roles.includes(r)) ?? roles[0];
  return ROLE_LABELS[top] ?? top;
}
