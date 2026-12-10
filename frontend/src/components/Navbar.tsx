import React, { useEffect, useLayoutEffect, useRef, useState } from 'react';
import { NavLink, useLocation, useNavigate } from 'react-router-dom';
import { useSelector } from 'react-redux';
import { RootState } from '../store';
import { ChevronDown, LogOut } from 'lucide-react';
import { useAuth } from '../contexts/AuthContext';
import { Logo } from './Logo';
import { useFarmerMode } from '../hooks/useFarmerMode';
import { fitNav, initials, NAV_ITEMS, type NavFit, type NavItem, topRoleLabel, visibleNavItems } from './navItems';

/** Khoảng cách giữa hai tab (gap-1) */
const TAB_GAP = 4;

const tabClass = (active: boolean) =>
  `flex items-center px-2.5 xl:px-3 text-sm whitespace-nowrap border-b-2 transition-colors ${
    active ? 'border-white text-white font-semibold' : 'border-transparent text-white/70 hover:text-white'}`;

/**
 * Đo chỗ trống của thanh tab và độ rộng thật của từng nhãn (một hàng ẩn, chữ đậm như tab đang chọn), rồi để fitNav
 * chọn nhãn dài, nhãn ngắn hay gom bớt vào "Thêm". Đo lại khi cửa sổ đổi cỡ, khi font tải xong hoặc khi danh sách đổi.
 */
function useNavFit(items: NavItem[]) {
  const slotRef = useRef<HTMLDivElement>(null);
  const measureRef = useRef<HTMLDivElement>(null);
  const [fit, setFit] = useState<NavFit>({ labels: 'full', inline: items.length });
  const itemsKey = items.map((item) => item.path).join();

  useLayoutEffect(() => {
    const slot = slotRef.current;
    const measure = measureRef.current;
    if (!slot || !measure) return;
    const widths = (selector: string) =>
      Array.from(measure.querySelectorAll<HTMLElement>(selector), (el) => el.offsetWidth + TAB_GAP);
    const update = () => {
      // Mỗi tab tính thêm một khoảng cách, nên chỗ trống cũng cộng một khoảng cho tab cuối
      const next = fitNav(slot.clientWidth + TAB_GAP, widths('[data-full]'), widths('[data-short]'),
        widths('[data-more]')[0] ?? 0);
      setFit((prev) => (prev.labels === next.labels && prev.inline === next.inline ? prev : next));
    };
    update();
    const observer = new ResizeObserver(update);
    observer.observe(slot);
    observer.observe(measure);
    return () => observer.disconnect();
  }, [itemsKey]);

  return { slotRef, measureRef, fit };
}

export function Navbar() {
  const isOfflineMode = useSelector((state: RootState) => state.network.isOfflineMode);
  const { user, logout, hasRole } = useAuth();
  const farmer = useFarmerMode();
  const navigate = useNavigate();
  const navItems = visibleNavItems(NAV_ITEMS, hasRole, farmer.on);
  const roleLabel = topRoleLabel(user?.roles);
  const { pathname } = useLocation();
  const { slotRef, measureRef, fit } = useNavFit(navItems);
  const inline = navItems.slice(0, fit.inline);
  const overflow = navItems.slice(fit.inline);
  const overflowActive = overflow.some((item) => (item.path === '/' ? pathname === '/' : pathname.startsWith(item.path)));

  const [moreOpen, setMoreOpen] = useState(false);
  // Đóng menu "Thêm" khi đổi trang
  const [lastPath, setLastPath] = useState(pathname);
  if (lastPath !== pathname) {
    setLastPath(pathname);
    setMoreOpen(false);
  }
  useEffect(() => {
    if (!moreOpen) return;
    const onKey = (e: KeyboardEvent) => e.key === 'Escape' && setMoreOpen(false);
    window.addEventListener('keydown', onKey);
    return () => window.removeEventListener('keydown', onKey);
  }, [moreOpen]);

  const status = (
    <span
      title={isOfflineMode ? 'API không phản hồi — đang hiển thị dữ liệu mẫu (chế độ dev)' : 'Đang nhận dữ liệu từ máy chủ'}
      className="flex items-center gap-1.5 text-xs text-white/80 whitespace-nowrap"
    >
      <span className={`dot ${isOfflineMode ? 'bg-orange-400' : 'bg-green-400'}`} />
      <span className="hidden xl:inline">{isOfflineMode ? 'Dữ liệu mẫu' : 'Trực tuyến'}</span>
    </span>
  );

  return (
    <header className="relative h-14 bg-primary flex items-center justify-between px-4 lg:px-6 z-[1100] shrink-0">
      <div className="flex flex-1 items-center min-w-0 h-full">
        <NavLink to="/" className="mr-6 xl:mr-10 shrink-0" aria-label="AquaMekong — Tổng quan">
          <Logo tone="light" />
        </NavLink>
        {/* Tab chữ, tab đang chọn gạch chân (≥ lg). Không đủ chỗ thì nhãn ngắn, rồi gom các tab cuối vào "Thêm" */}
        <div ref={slotRef} className="relative hidden lg:flex flex-1 min-w-0 h-full">
          {/* Khung cắt: hàng đo dài hơn cửa sổ không được làm trang cuộn ngang */}
          <div aria-hidden="true" className="invisible pointer-events-none absolute inset-0 overflow-hidden">
            <div ref={measureRef} className="flex w-max">
              {navItems.map((item) => <span key={item.path} data-full className={tabClass(true)}>{item.label}</span>)}
              {navItems.map((item) => <span key={item.path} data-short className={tabClass(true)}>{item.short}</span>)}
              <span data-more className={`${tabClass(true)} gap-1`}>Thêm<ChevronDown className="w-4 h-4" /></span>
            </div>
          </div>
          <nav aria-label="Điều hướng chính" className="flex h-full items-stretch gap-1">
            {inline.map((item) => (
              <NavLink key={item.path} to={item.path} end={item.path === '/'} title={item.label}
                className={({ isActive }) => tabClass(isActive)}>
                {fit.labels === 'full' ? item.label : item.short}
              </NavLink>
            ))}
            {overflow.length > 0 && (
              <div className="relative flex">
                <button type="button" aria-haspopup="true" aria-expanded={moreOpen}
                  onClick={() => setMoreOpen((open) => !open)} className={`${tabClass(overflowActive)} gap-1`}>
                  Thêm
                  <ChevronDown className={`w-4 h-4 transition-transform ${moreOpen ? 'rotate-180' : ''}`} aria-hidden="true" />
                </button>
                {moreOpen && (
                  <>
                    <button type="button" aria-label="Đóng" tabIndex={-1} className="fixed inset-0 cursor-default"
                      onClick={() => setMoreOpen(false)} />
                    <div className="absolute left-0 top-full mt-1 min-w-48 py-1 rounded-lg border border-gray-200 bg-white shadow-lg">
                      {overflow.map((item) => (
                        <NavLink key={item.path} to={item.path} end={item.path === '/'}
                          className={({ isActive }) => `block px-3 py-2 text-sm whitespace-nowrap ${
                            isActive ? 'bg-primary-50 text-primary font-semibold' : 'text-gray-700 hover:bg-gray-50'}`}>
                          {item.label}
                        </NavLink>
                      ))}
                    </div>
                  </>
                )}
              </div>
            )}
          </nav>
        </div>
      </div>

      <div className="flex shrink-0 items-center gap-3 xl:gap-4 ml-3">
        {/* Chế độ Nông dân: một màn hình "Tuần này lấy nước được không?" (≥ lg; điện thoại: trong "Thêm") */}
        <button type="button" role="switch" aria-checked={farmer.on}
          onClick={() => {
            farmer.setOn(!farmer.on);
            if (!farmer.on) navigate('/nong-dan');
          }}
          className="hidden lg:inline-flex items-center gap-2 px-2.5 py-1.5 rounded-md text-sm text-white/80 hover:text-white hover:bg-white/10 whitespace-nowrap">
          <span className={`relative inline-block h-4 w-7 rounded-full transition-colors ${farmer.on ? 'bg-white' : 'bg-white/30'}`} aria-hidden="true">
            <span className={`absolute top-0.5 h-3 w-3 rounded-full transition-all ${farmer.on ? 'left-3.5 bg-primary' : 'left-0.5 bg-white'}`} />
          </span>
          Chế độ Nông dân
        </button>
        {status}

        {/* User + đăng xuất (≥ lg) */}
        {user && (
          <div className="hidden lg:flex items-center gap-1 text-white">
            <NavLink to="/account" title="Tài khoản / đổi mật khẩu"
              className="flex items-center gap-2 px-2 py-1 rounded-md hover:bg-white/10">
              <span className="flex h-7 w-7 items-center justify-center rounded-full bg-white/15 text-xs font-semibold">
                {initials(user.fullName || user.username)}
              </span>
              <span className="leading-tight hidden xl:block text-left">
                <span className="block text-sm font-medium whitespace-nowrap">{user.fullName || user.username}</span>
                {roleLabel && <span className="block text-[11px] text-white/60 whitespace-nowrap">{roleLabel}</span>}
              </span>
            </NavLink>
            <button onClick={() => logout()} title="Đăng xuất"
              className="flex items-center gap-1.5 px-2.5 py-1.5 rounded-md text-sm text-white/80 hover:text-white hover:bg-white/10 whitespace-nowrap">
              <LogOut className="w-4 h-4" />
              <span className="hidden xl:inline">Đăng xuất</span>
            </button>
          </div>
        )}

        {/* Chưa đăng nhập: vẫn xem được dữ liệu, nút đăng nhập để nhận cảnh báo / thao tác */}
        {!user && (
          <NavLink to="/login" state={{ from: pathname }}
            className="inline-flex items-center px-3 py-1.5 rounded-md text-sm font-medium bg-white text-primary hover:bg-white/90 whitespace-nowrap">
            Đăng nhập
          </NavLink>
        )}
      </div>
    </header>
  );
}
