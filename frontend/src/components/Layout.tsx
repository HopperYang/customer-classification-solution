import { useCallback, useEffect, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { api, clearToken } from '../api/client';
import type { AppNotification } from '../types';

interface LayoutProps {
  children: React.ReactNode;
}

export default function Layout({ children }: LayoutProps) {
  const navigate = useNavigate();
  const [open, setOpen] = useState(false);
  const [notifications, setNotifications] = useState<AppNotification[]>([]);

  const loadNotifications = useCallback(async () => {
    try {
      setNotifications(await api.listNotifications());
    } catch {
      /* 未登录或无权限时忽略 */
    }
  }, []);

  useEffect(() => {
    void loadNotifications();
    const timer = window.setInterval(() => void loadNotifications(), 30_000);
    return () => window.clearInterval(timer);
  }, [loadNotifications]);

  const unread = notifications.filter((n) => !n.read).length;

  const logout = () => {
    clearToken();
    navigate('/login');
  };

  const onOpenNotification = async (n: AppNotification) => {
    if (!n.read) {
      try {
        await api.markNotificationRead(n.id);
        setNotifications((prev) =>
          prev.map((x) => (x.id === n.id ? { ...x, read: true } : x)),
        );
      } catch {
        /* ignore */
      }
    }
    setOpen(false);
    navigate('/pending');
  };

  return (
    <div className="app-shell">
      <header className="app-header">
        <div className="brand">客户分类分级规则引擎</div>
        <nav className="nav">
          <Link to="/rules">评分规则</Link>
          <Link to="/metadata">元数据中心</Link>
          <Link to="/pending">待审批</Link>
          <Link to="/preview">客户试算</Link>
          <Link to="/admin/field-schemas">字段管理</Link>
        </nav>
        <div className="notify-wrap">
          <button
            type="button"
            className="notify-bell"
            aria-label="通知"
            title="通知"
            onClick={() => setOpen((v) => !v)}
          >
            <svg
              className="notify-bell-icon"
              viewBox="0 0 24 24"
              width="20"
              height="20"
              aria-hidden="true"
              focusable="false"
            >
              <path
                fill="currentColor"
                d="M12 22a2.5 2.5 0 0 0 2.45-2h-4.9A2.5 2.5 0 0 0 12 22Zm6-6v-5a6 6 0 1 0-12 0v5l-2 2v1h16v-1l-2-2Z"
              />
            </svg>
            {unread > 0 && <span className="notify-badge">{unread > 99 ? '99+' : unread}</span>}
          </button>
          {open && (
            <div className="notify-dropdown">
              <div className="notify-dropdown-head">
                <strong>站内通知</strong>
                <button type="button" className="btn-link" onClick={() => void loadNotifications()}>
                  刷新
                </button>
              </div>
              {notifications.length === 0 ? (
                <p className="muted notify-empty">暂无通知</p>
              ) : (
                <ul className="notify-list">
                  {notifications.slice(0, 12).map((n) => (
                    <li key={n.id}>
                      <button
                        type="button"
                        className={`notify-item ${n.read ? '' : 'unread'}`}
                        onClick={() => void onOpenNotification(n)}
                      >
                        <span>{n.title}</span>
                        {n.createdAt && (
                          <small>{new Date(n.createdAt).toLocaleString()}</small>
                        )}
                      </button>
                    </li>
                  ))}
                </ul>
              )}
              <Link className="notify-footer" to="/pending" onClick={() => setOpen(false)}>
                查看待审批 →
              </Link>
            </div>
          )}
        </div>
        <button type="button" className="btn-secondary" onClick={logout}>
          退出
        </button>
      </header>
      <main className="app-main">{children}</main>
    </div>
  );
}
