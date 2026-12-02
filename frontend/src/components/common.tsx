import { Space, Tag, Typography } from 'antd';
import dayjs from 'dayjs';
import relativeTime from 'dayjs/plugin/relativeTime';
import type { ReactNode } from 'react';
import type { CounterStatus, JourneyStatus, Priority, StageStatus } from '../api/types';

dayjs.extend(relativeTime);

export const fmtTime = (v?: string) => (v ? dayjs(v).format('HH:mm') : '—');
export const fmtDateTime = (v?: string) => (v ? dayjs(v).format('DD MMM YYYY, HH:mm') : '—');
export const fmtAgo = (v?: string) => (v ? dayjs(v).fromNow() : '—');
export const fmtMinutes = (m?: number | null) =>
  m === undefined || m === null ? '—' : m < 60 ? `${Math.round(m)} min` : `${Math.floor(m / 60)} h ${Math.round(m % 60)} min`;

const STAGE: Record<StageStatus, { color: string; label: string }> = {
  LOCKED: { color: 'default', label: 'Upcoming' },
  WAITING: { color: 'blue', label: 'Waiting' },
  CALLED: { color: 'orange', label: 'Called' },
  IN_SERVICE: { color: 'purple', label: 'In service' },
  COMPLETED: { color: 'green', label: 'Completed' },
  SKIPPED: { color: 'cyan', label: 'Skipped' },
  NO_SHOW: { color: 'red', label: 'Missed' },
  CANCELLED: { color: 'default', label: 'Cancelled' },
};

export const stageLabel = (s: StageStatus) => STAGE[s].label;

export function StageTag({ status }: { status: StageStatus }) {
  return <Tag color={STAGE[status].color}>{STAGE[status].label}</Tag>;
}

const JOURNEY: Record<JourneyStatus, string> = {
  ACTIVE: 'processing', COMPLETED: 'success', CANCELLED: 'default', EXPIRED: 'warning',
};

export function JourneyTag({ status }: { status: JourneyStatus }) {
  return <Tag color={JOURNEY[status]}>{status.charAt(0) + status.slice(1).toLowerCase()}</Tag>;
}

export function PriorityTag({ priority }: { priority: Priority }) {
  if (priority === 'NORMAL') return <Tag>Normal</Tag>;
  return <Tag color={priority === 'EMERGENCY' ? 'red' : 'gold'}>{priority === 'EMERGENCY' ? 'Emergency' : 'Priority'}</Tag>;
}

export function CounterStatusTag({ status }: { status: CounterStatus }) {
  const color = status === 'OPEN' ? 'green' : status === 'PAUSED' ? 'orange' : 'default';
  return <Tag color={color}>{status.charAt(0) + status.slice(1).toLowerCase()}</Tag>;
}

export function ActiveTag({ active }: { active: boolean }) {
  return active ? <Tag color="green">Active</Tag> : <Tag>Inactive</Tag>;
}

export function PageHeader({ title, subtitle, extra }: { title: ReactNode; subtitle?: ReactNode; extra?: ReactNode }) {
  return (
    <div className="page-header">
      <div>
        <Typography.Title level={3} style={{ margin: 0 }}>{title}</Typography.Title>
        {subtitle && <Typography.Text type="secondary">{subtitle}</Typography.Text>}
      </div>
      {extra && <Space wrap>{extra}</Space>}
    </div>
  );
}

export const LOAD_COLORS: Record<string, string> = {
  IDLE: '#8c8c8c', LOW: '#389e0d', MEDIUM: '#d48806', HIGH: '#d4380d', CRITICAL: '#a8071a',
};

export function downloadBlob(blob: Blob, filename: string) {
  const url = URL.createObjectURL(blob);
  const a = document.createElement('a');
  a.href = url;
  a.download = filename;
  a.click();
  URL.revokeObjectURL(url);
}
