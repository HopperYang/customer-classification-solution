import { Navigate, Route, Routes } from 'react-router-dom';
import ProtectedRoute from './components/ProtectedRoute';
import FieldSchemasAdminPage from './pages/FieldSchemasAdminPage';
import LoginPage from './pages/LoginPage';
import PreviewPage from './pages/PreviewPage';
import RiskLevelPage from './pages/RiskLevelPage';
import RulesPage from './pages/RulesPage';

export default function App() {
  return (
    <Routes>
      <Route path="/login" element={<LoginPage />} />
      <Route element={<ProtectedRoute />}>
        <Route path="/" element={<Navigate to="/rules/base" replace />} />
        <Route path="/rules/:type" element={<RulesPage />} />
        <Route path="/preview" element={<PreviewPage />} />
        <Route path="/risk-levels" element={<RiskLevelPage />} />
        <Route path="/admin/field-schemas" element={<FieldSchemasAdminPage />} />
      </Route>
      <Route path="*" element={<Navigate to="/rules/base" replace />} />
    </Routes>
  );
}
