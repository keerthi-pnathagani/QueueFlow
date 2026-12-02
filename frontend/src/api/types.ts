// Mirrors the backend DTOs (com.queueflow.dto.*)

export type Role = 'ADMIN' | 'STAFF' | 'CUSTOMER';
export type CounterStatus = 'OPEN' | 'PAUSED' | 'CLOSED';
export type JourneyStatus = 'ACTIVE' | 'COMPLETED' | 'CANCELLED' | 'EXPIRED';
export type Priority = 'NORMAL' | 'PRIORITY' | 'EMERGENCY';
export type Channel = 'ONLINE' | 'WALK_IN';
export type StageStatus =
  | 'LOCKED' | 'WAITING' | 'CALLED' | 'IN_SERVICE' | 'COMPLETED' | 'SKIPPED' | 'NO_SHOW' | 'CANCELLED';

export interface PageResponse<T> {
  content: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

export interface ApiError {
  status: number;
  code: string;
  message: string;
  fieldErrors?: Record<string, string>;
}

export interface User {
  id: number;
  fullName: string;
  email: string;
  phone?: string;
  role: Role;
  departmentId?: number;
  departmentName?: string;
  active: boolean;
  emailNotifications: boolean;
  lastLoginAt?: string;
  createdAt: string;
}

export type EmailStatus = 'PENDING' | 'SENDING' | 'SENT' | 'FAILED' | 'SKIPPED';

export interface EmailLogItem {
  id: number;
  recipient: string;
  recipientName?: string;
  category: string;
  subject: string;
  status: EmailStatus;
  attempts: number;
  lastError?: string;
  createdAt: string;
  sentAt?: string;
}

export interface AuthResponse {
  accessToken: string;
  tokenType: string;
  expiresIn: number;
  user: User;
}

export interface CustomerLookup {
  id: number;
  fullName: string;
  email: string;
  phone?: string;
}

export interface IdName {
  id: number;
  name: string;
}

export interface Department {
  id: number;
  code: string;
  name: string;
  description?: string;
  location?: string;
  openTime?: string;
  closeTime?: string;
  active: boolean;
  serviceCount: number;
  counterCount: number;
  openCounterCount: number;
}

export interface Service {
  id: number;
  departmentId: number;
  departmentCode: string;
  departmentName: string;
  code: string;
  name: string;
  description?: string;
  avgServiceMinutes: number;
  targetWaitMinutes: number;
  active: boolean;
}

export interface Counter {
  id: number;
  departmentId: number;
  departmentCode: string;
  departmentName: string;
  code: string;
  name: string;
  status: CounterStatus;
  operatorId?: number;
  operatorName?: string;
  active: boolean;
  services: IdName[];
}

export interface WorkflowStep {
  id: number;
  key: string;
  serviceId: number;
  serviceName: string;
  departmentId: number;
  departmentCode: string;
  departmentName: string;
  stepOrder: number;
  avgServiceMinutes: number;
  prerequisiteIds: number[];
  prerequisiteKeys: string[];
}

export interface Workflow {
  id: number;
  code: string;
  name: string;
  description?: string;
  category?: string;
  active: boolean;
  estimatedMinutes: number;
  steps: WorkflowStep[];
}

export interface StepRequest {
  key: string;
  serviceId: number;
  stepOrder: number;
  prerequisiteKeys: string[];
}

export interface Stage {
  id: number;
  journeyId: number;
  stepOrder: number;
  serviceId: number;
  serviceName: string;
  departmentId: number;
  departmentCode: string;
  departmentName: string;
  departmentLocation?: string;
  status: StageStatus;
  tokenNumber?: string;
  counterId?: number;
  counterName?: string;
  servedByName?: string;
  queuedAt?: string;
  calledAt?: string;
  startedAt?: string;
  completedAt?: string;
  recallCount: number;
  notes?: string;
  statusReason?: string;
  prerequisiteIds: number[];
  referral: boolean;
  queuePosition?: number;
  estimatedWaitMinutes?: number;
}

export interface Journey {
  id: number;
  referenceNo: string;
  customerId: number;
  customerName: string;
  customerPhone?: string;
  workflowId?: number;
  workflowName: string;
  status: JourneyStatus;
  priority: Priority;
  channel: Channel;
  notes?: string;
  createdAt: string;
  completedAt?: string;
  cancelledAt?: string;
  cancelReason?: string;
  progressPercent: number;
  estimatedRemainingMinutes: number;
  currentStage?: Stage;
  stages: Stage[];
}

export interface JourneySummary {
  id: number;
  referenceNo: string;
  customerName: string;
  customerPhone?: string;
  workflowName: string;
  status: JourneyStatus;
  priority: Priority;
  channel: Channel;
  progressPercent: number;
  currentLocation?: string;
  createdAt: string;
  completedAt?: string;
}

export interface QueueTicket {
  stageId: number;
  journeyId: number;
  referenceNo: string;
  tokenNumber: string;
  customerId: number;
  customerName: string;
  customerPhone?: string;
  serviceId: number;
  serviceName: string;
  status: StageStatus;
  priority: Priority;
  queuedAt: string;
  waitingMinutes: number;
  counterId?: number;
  counterName?: string;
  position: number;
  busyElsewhere: boolean;
  slaBreached: boolean;
}

export interface CounterConsole {
  counter: Counter;
  current?: QueueTicket;
  currentJourney?: Journey;
  assignedQueue: QueueTicket[];
  departmentQueue: QueueTicket[];
  stats: { servedToday: number; avgServiceMinutesToday: number };
}

export interface DepartmentLoad {
  departmentId: number;
  code: string;
  name: string;
  location?: string;
  waiting: number;
  called: number;
  inService: number;
  openCounters: number;
  pausedCounters: number;
  totalCounters: number;
  longestWaitMinutes: number;
  avgServiceMinutes: number;
  estimatedClearMinutes: number;
  slaBreaches: number;
  loadLevel: 'IDLE' | 'LOW' | 'MEDIUM' | 'HIGH' | 'CRITICAL';
}

export interface DisplayBoard {
  generatedAt: string;
  departments: {
    id: number;
    code: string;
    name: string;
    location?: string;
    nowServing: { tokenNumber: string; counterName: string; status: StageStatus; calledAt: string }[];
    upNext: string[];
    waiting: number;
    estimatedWaitMinutes: number;
  }[];
}

export interface Notification {
  id: number;
  type: string;
  title: string;
  message: string;
  journeyId?: number;
  read: boolean;
  createdAt: string;
}

export interface AuditLog {
  id: number;
  actorId?: number;
  actorName?: string;
  action: string;
  entityType: string;
  entityId?: number;
  details?: string;
  createdAt: string;
}

export interface AnalyticsReport {
  from: string;
  to: string;
  summary: {
    totalJourneys: number;
    completedJourneys: number;
    activeJourneys: number;
    cancelledJourneys: number;
    expiredJourneys: number;
    completionRate: number;
    stagesServed: number;
    avgWaitMinutes: number;
    avgServiceMinutes: number;
    avgJourneyMinutes: number;
    slaBreachRate: number;
    noShows: number;
    walkIns: number;
    online: number;
  };
  daily: { date: string; journeys: number; completed: number; avgWaitMinutes: number }[];
  hourly: { hour: number; arrivals: number; served: number }[];
  departments: {
    departmentId: number; code: string; name: string; served: number; avgWaitMinutes: number;
    maxWaitMinutes: number; avgServiceMinutes: number; slaBreachRate: number; noShows: number; skipped: number;
  }[];
  counters: { counterId: number; counterName: string; departmentName: string; served: number; avgServiceMinutes: number; busyMinutes: number }[];
  staff: { userId: number; name: string; departmentName: string; served: number; avgServiceMinutes: number }[];
  workflows: { workflowName: string; journeys: number; completed: number; avgJourneyMinutes: number }[];
}
