import { Navigate, Outlet } from 'react-router-dom';
import { getToken } from '../api/client';
import Layout from '../components/Layout';

export default function ProtectedRoute() {
  if (!getToken()) {
    return <Navigate to="/login" replace />;
  }
  return (
    <Layout>
      <Outlet />
    </Layout>
  );
}
