import { Navigate, Route, Routes } from 'react-router-dom';
import ProtectedRoute from './components/ProtectedRoute';
import FieldSchemasAdminPage from './pages/FieldSchemasAdminPage';
import LoginPage from './pages/LoginPage';
import MetadataPage from './pages/MetadataPage';
import PendingApprovalsPage from './pages/PendingApprovalsPage';
import PreviewPage from './pages/PreviewPage';
import RulesPage from './pages/RulesPage';

export default function App() {
  return (
    <Routes>
      <Route path="/login" element={<LoginPage />} />
      <Route element={<ProtectedRoute />}>
        <Route path="/" element={<Navigate to="/rules" replace />} />
        <Route path="/rules" element={<RulesPage />} />
        <Route path="/rules/:type" element={<Navigate to="/rules" replace />} />
        <Route path="/metadata" element={<MetadataPage />} />
        <Route path="/pending" element={<PendingApprovalsPage />} />
        <Route path="/preview" element={<PreviewPage />} />
        <Route path="/risk-levels" element={<Navigate to="/metadata" replace />} />
        <Route path="/admin/field-schemas" element={<FieldSchemasAdminPage />} />
      </Route>
      <Route path="*" element={<Navigate to="/rules" replace />} />
    </Routes>
  );
}
