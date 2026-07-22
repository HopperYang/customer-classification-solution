import { Link, useNavigate } from 'react-router-dom';
import { clearToken } from '../api/client';

interface LayoutProps {
  children: React.ReactNode;
}

export default function Layout({ children }: LayoutProps) {
  const navigate = useNavigate();

  const logout = () => {
    clearToken();
    navigate('/login');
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
        <button type="button" className="btn-secondary" onClick={logout}>
          退出
        </button>
      </header>
      <main className="app-main">{children}</main>
    </div>
  );
}
