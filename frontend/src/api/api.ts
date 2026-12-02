import { http } from './client';
import type * as T from './types';

const get = <R>(url: string, params?: object) => http.get<R>(url, { params }).then((r) => r.data);
const post = <R>(url: string, body?: unknown) => http.post<R>(url, body).then((r) => r.data);
const put = <R>(url: string, body?: unknown) => http.put<R>(url, body).then((r) => r.data);
const patch = <R>(url: string, body?: unknown) => http.patch<R>(url, body).then((r) => r.data);

export const authApi = {
  login: (email: string, password: string) => post<T.AuthResponse>('/auth/login', { email, password }),
  register: (body: { fullName: string; email: string; phone?: string; password: string }) =>
    post<T.AuthResponse>('/auth/register', body),
  me: () => get<T.User>('/auth/me'),
  updateProfile: (body: { fullName: string; phone?: string; emailNotifications?: boolean }) => put<T.User>('/auth/me', body),
  forgotPassword: (email: string) => post<void>('/auth/forgot-password', { email }),
  resetPassword: (token: string, newPassword: string) => post<void>('/auth/reset-password', { token, newPassword }),
  changePassword: (currentPassword: string, newPassword: string) =>
    post<void>('/auth/change-password', { currentPassword, newPassword }),
};

export const userApi = {
  search: (params: { role?: T.Role; active?: boolean; q?: string; page?: number; size?: number }) =>
    get<T.PageResponse<T.User>>('/users', params),
  create: (body: object) => post<T.User>('/users', body),
  update: (id: number, body: object) => put<T.User>(`/users/${id}`, body),
  setActive: (id: number, active: boolean) => patch<T.User>(`/users/${id}/status`, { active }),
  resetPassword: (id: number, newPassword: string) => post<void>(`/users/${id}/reset-password`, { newPassword }),
  customers: (q: string) => get<T.CustomerLookup[]>('/customers', { q }),
};

export const masterApi = {
  departments: (activeOnly = false) => get<T.Department[]>('/departments', { activeOnly }),
  createDepartment: (body: object) => post<T.Department>('/departments', body),
  updateDepartment: (id: number, body: object) => put<T.Department>(`/departments/${id}`, body),
  setDepartmentActive: (id: number, active: boolean) => patch<T.Department>(`/departments/${id}/status`, { active }),

  services: (departmentId?: number, activeOnly = false) => get<T.Service[]>('/services', { departmentId, activeOnly }),
  createService: (body: object) => post<T.Service>('/services', body),
  updateService: (id: number, body: object) => put<T.Service>(`/services/${id}`, body),
  setServiceActive: (id: number, active: boolean) => patch<T.Service>(`/services/${id}/status`, { active }),

  counters: (departmentId?: number) => get<T.Counter[]>('/counters', { departmentId }),
  createCounter: (body: object) => post<T.Counter>('/counters', body),
  updateCounter: (id: number, body: object) => put<T.Counter>(`/counters/${id}`, body),
  setCounterActive: (id: number, active: boolean) => patch<T.Counter>(`/counters/${id}/status`, { active }),

  workflows: (activeOnly = false) => get<T.Workflow[]>('/workflows', { activeOnly }),
  workflow: (id: number) => get<T.Workflow>(`/workflows/${id}`),
  createWorkflow: (body: object) => post<T.Workflow>('/workflows', body),
  updateWorkflow: (id: number, body: object) => put<T.Workflow>(`/workflows/${id}`, body),
  setWorkflowActive: (id: number, active: boolean) => patch<T.Workflow>(`/workflows/${id}/status`, { active }),
};

export const journeyApi = {
  start: (workflowId: number, notes?: string) => post<T.Journey>('/journeys', { workflowId, notes }),
  walkIn: (body: object) => post<T.Journey>('/journeys/walk-in', body),
  myActive: () => get<T.Journey[]>('/journeys/my'),
  myHistory: () => get<T.JourneySummary[]>('/journeys/my/history'),
  get: (id: number) => get<T.Journey>(`/journeys/${id}`),
  byReference: (ref: string) => get<T.Journey>(`/journeys/reference/${encodeURIComponent(ref)}`),
  search: (params: { status?: T.JourneyStatus; q?: string; from?: string; to?: string; page?: number; size?: number }) =>
    get<T.PageResponse<T.JourneySummary>>('/journeys', params),
  cancel: (id: number, reason?: string) => post<T.Journey>(`/journeys/${id}/cancel`, { reason }),
  changePriority: (id: number, priority: T.Priority) => patch<T.Journey>(`/journeys/${id}/priority`, { priority }),
};

export const queueApi = {
  operating: () => http.get<T.Counter>('/counters/operating').then((r) => (r.status === 204 ? null : r.data)),
  console: (counterId: number) => get<T.CounterConsole>(`/counters/${counterId}/console`),
  open: (counterId: number) => post<T.CounterConsole>(`/counters/${counterId}/open`),
  pause: (counterId: number) => post<T.CounterConsole>(`/counters/${counterId}/pause`),
  resume: (counterId: number) => post<T.CounterConsole>(`/counters/${counterId}/resume`),
  close: (counterId: number) => post<T.CounterConsole>(`/counters/${counterId}/close`),
  callNext: (counterId: number) => post<T.CounterConsole>(`/counters/${counterId}/call-next`),
  callSpecific: (counterId: number, stageId: number) => post<T.CounterConsole>(`/counters/${counterId}/call/${stageId}`),
  recall: (stageId: number) => post<T.CounterConsole>(`/stages/${stageId}/recall`),
  start: (stageId: number) => post<T.CounterConsole>(`/stages/${stageId}/start`),
  complete: (stageId: number, notes?: string) => post<T.CounterConsole>(`/stages/${stageId}/complete`, { notes }),
  noShow: (stageId: number) => post<T.CounterConsole>(`/stages/${stageId}/no-show`),
  skip: (stageId: number, reason?: string) => post<T.Stage>(`/stages/${stageId}/skip`, { reason }),
  requeue: (stageId: number) => post<T.Stage>(`/stages/${stageId}/requeue`),
  transfer: (stageId: number, targetCounterId: number, reason?: string) =>
    post<T.Stage>(`/stages/${stageId}/transfer`, { targetCounterId, reason }),
  refer: (stageId: number, serviceId: number, notes?: string, blocksDownstream = true) =>
    post<T.Stage>(`/stages/${stageId}/refer`, { serviceId, notes, blocksDownstream }),
  overview: () => get<T.DepartmentLoad[]>('/queues/overview'),
  departmentQueue: (departmentId: number) => get<T.QueueTicket[]>(`/queues/departments/${departmentId}`),
  display: (departmentId?: number) => get<T.DisplayBoard>('/public/display', { departmentId }),
};

export const emailApi = {
  search: (params: { status?: T.EmailStatus; q?: string; page?: number; size?: number }) =>
    get<T.PageResponse<T.EmailLogItem>>('/admin/emails', params),
  body: (id: number) => http.get<string>(`/admin/emails/${id}/body`, { responseType: 'text' }).then((r) => r.data),
  resend: (id: number) => post<T.EmailLogItem>(`/admin/emails/${id}/resend`),
  test: (to: string) => post<void>('/admin/emails/test', { to }),
  dailyReport: () => post<{ recipients: number }>('/admin/emails/daily-report'),
};

export const platformApi = {
  notifications: (limit = 30) => get<T.Notification[]>('/notifications', { limit }),
  unreadCount: () => get<{ unread: number }>('/notifications/unread-count'),
  markRead: (id: number) => post<void>(`/notifications/${id}/read`),
  markAllRead: () => post<void>('/notifications/read-all'),
  report: (from: string, to: string) => get<T.AnalyticsReport>('/analytics/report', { from, to }),
  exportCsv: (from: string, to: string) =>
    http.get<Blob>('/analytics/export', { params: { from, to }, responseType: 'blob' }).then((r) => r.data),
  auditLogs: (params: { entityType?: string; q?: string; from?: string; to?: string; page?: number; size?: number }) =>
    get<T.PageResponse<T.AuditLog>>('/audit-logs', params),
};
