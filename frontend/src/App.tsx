import { Spin } from 'antd';
import type { ReactNode } from 'react';
import { Navigate, Route, Routes, useLocation } from 'react-router-dom';
import type { Role } from './api/types';
import { homePathFor, useAuth } from './auth/AuthContext';
import AppLayout from './layouts/AppLayout';
import AdminDashboard from './pages/admin/AdminDashboard';
import AuditLogPage from './pages/admin/AuditLogPage';
import EmailLogPage from './pages/admin/EmailLogPage';
import CountersPage from './pages/admin/CountersPage';
import DepartmentsPage from './pages/admin/DepartmentsPage';
import JourneysPage from './pages/admin/JourneysPage';
import ReportsPage from './pages/admin/ReportsPage';
import ServicesPage from './pages/admin/ServicesPage';
import UsersPage from './pages/admin/UsersPage';
import WorkflowsPage from './pages/admin/WorkflowsPage';
import CustomerDashboard from './pages/customer/CustomerDashboard';
import HistoryPage from './pages/customer/HistoryPage';
import NewRequestPage from './pages/customer/NewRequestPage';
import DisplayBoardPage from './pages/public/DisplayBoardPage';
import ForgotPasswordPage from './pages/public/ForgotPasswordPage';
import ResetPasswordPage from './pages/public/ResetPasswordPage';
import LoginPage from './pages/public/LoginPage';
import RegisterPage from './pages/public/RegisterPage';
import JourneyDetailPage from './pages/shared/JourneyDetailPage';
import ProfilePage from './pages/shared/ProfilePage';
import CounterConsolePage from './pages/staff/CounterConsolePage';
import DepartmentQueuesPage from './pages/staff/DepartmentQueuesPage';
import JourneyLookupPage from './pages/staff/JourneyLookupPage';
import WalkInPage from './pages/staff/WalkInPage';
import { RealtimeProvider } from './realtime/RealtimeProvider';

function RequireAuth({ roles, children }: { roles?: Role[]; children: ReactNode }) {
  const { user, token, loading } = useAuth();
  const location = useLocation();
  if (token && (loading || !user)) {
    return <div className="center-screen"><Spin size="large" /></div>;
  }
  if (!user) return <Navigate to="/login" replace state={{ from: location.pathname }} />;
  if (roles && !roles.includes(user.role)) return <Navigate to={homePathFor(user.role)} replace />;
  return <>{children}</>;
}

function Home() {
  const { user, token, loading } = useAuth();
  if (token && (loading || !user)) return <div className="center-screen"><Spin size="large" /></div>;
  return <Navigate to={user ? homePathFor(user.role) : '/login'} replace />;
}

const STAFF: Role[] = ['STAFF', 'ADMIN'];
const ADMIN: Role[] = ['ADMIN'];
const CUSTOMER: Role[] = ['CUSTOMER'];

export default function App() {
  const { token } = useAuth();
  return (
    <Routes>
      <Route path="/login" element={<LoginPage />} />
      <Route path="/register" element={<RegisterPage />} />
      <Route path="/forgot-password" element={<ForgotPasswordPage />} />
      <Route path="/reset-password" element={<ResetPasswordPage />} />
      <Route path="/display" element={<RealtimeProvider token={null}><DisplayBoardPage /></RealtimeProvider>} />
      <Route
        element={
          <RequireAuth>
            <RealtimeProvider token={token}><AppLayout /></RealtimeProvider>
          </RequireAuth>
        }
      >
        <Route path="/my" element={<RequireAuth roles={CUSTOMER}><CustomerDashboard /></RequireAuth>} />
        <Route path="/my/new" element={<RequireAuth roles={CUSTOMER}><NewRequestPage /></RequireAuth>} />
        <Route path="/my/history" element={<RequireAuth roles={CUSTOMER}><HistoryPage /></RequireAuth>} />

        <Route path="/staff/console" element={<RequireAuth roles={STAFF}><CounterConsolePage /></RequireAuth>} />
        <Route path="/staff/walk-in" element={<RequireAuth roles={STAFF}><WalkInPage /></RequireAuth>} />
        <Route path="/staff/queues" element={<RequireAuth roles={STAFF}><DepartmentQueuesPage /></RequireAuth>} />
        <Route path="/staff/lookup" element={<RequireAuth roles={STAFF}><JourneyLookupPage /></RequireAuth>} />

        <Route path="/admin" element={<RequireAuth roles={ADMIN}><AdminDashboard /></RequireAuth>} />
        <Route path="/admin/reports" element={<RequireAuth roles={ADMIN}><ReportsPage /></RequireAuth>} />
        <Route path="/admin/journeys" element={<RequireAuth roles={ADMIN}><JourneysPage /></RequireAuth>} />
        <Route path="/admin/departments" element={<RequireAuth roles={ADMIN}><DepartmentsPage /></RequireAuth>} />
        <Route path="/admin/services" element={<RequireAuth roles={ADMIN}><ServicesPage /></RequireAuth>} />
        <Route path="/admin/counters" element={<RequireAuth roles={ADMIN}><CountersPage /></RequireAuth>} />
        <Route path="/admin/workflows" element={<RequireAuth roles={ADMIN}><WorkflowsPage /></RequireAuth>} />
        <Route path="/admin/users" element={<RequireAuth roles={ADMIN}><UsersPage /></RequireAuth>} />
        <Route path="/admin/audit" element={<RequireAuth roles={ADMIN}><AuditLogPage /></RequireAuth>} />
        <Route path="/admin/emails" element={<RequireAuth roles={ADMIN}><EmailLogPage /></RequireAuth>} />

        <Route path="/journeys/:id" element={<JourneyDetailPage />} />
        <Route path="/profile" element={<ProfilePage />} />
      </Route>
      <Route path="*" element={<Home />} />
    </Routes>
  );
}
