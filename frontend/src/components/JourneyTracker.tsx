import { ArrowRightOutlined, CheckCircleFilled, ClockCircleOutlined, LockOutlined } from '@ant-design/icons';
import { Alert, Card, Progress, Space, Tag, Tooltip, Typography } from 'antd';
import type { Journey, Stage } from '../api/types';
import { fmtMinutes, fmtTime, StageTag } from './common';

/** Groups stages into dependency levels so parallel stages sit side by side. */
export function stageLevels(stages: Stage[]): Stage[][] {
  const byId = new Map(stages.map((s) => [s.id, s]));
  const level = new Map<number, number>();
  const depth = (s: Stage, seen = new Set<number>()): number => {
    if (level.has(s.id)) return level.get(s.id)!;
    if (seen.has(s.id)) return 0;
    seen.add(s.id);
    const d = s.prerequisiteIds.length === 0
      ? 0
      : Math.max(...s.prerequisiteIds.map((p) => (byId.has(p) ? depth(byId.get(p)!, seen) + 1 : 0)));
    level.set(s.id, d);
    return d;
  };
  stages.forEach((s) => depth(s));
  const levels: Stage[][] = [];
  stages.forEach((s) => {
    const l = level.get(s.id)!;
    (levels[l] ??= []).push(s);
  });
  return levels.filter(Boolean);
}

function StageCard({ stage }: { stage: Stage }) {
  const active = stage.status === 'CALLED' || stage.status === 'IN_SERVICE';
  const icon = stage.status === 'COMPLETED' || stage.status === 'SKIPPED'
    ? <CheckCircleFilled style={{ color: '#389e0d' }} />
    : stage.status === 'LOCKED' ? <LockOutlined style={{ color: '#bfbfbf' }} /> : <ClockCircleOutlined style={{ color: '#1554d1' }} />;
  return (
    <div className={`stage-card stage-${stage.status.toLowerCase()} ${active ? 'stage-active' : ''}`}>
      <Space size={6} align="start" style={{ width: '100%', justifyContent: 'space-between' }}>
        <Space size={6}>{icon}<Typography.Text strong>{stage.serviceName}</Typography.Text></Space>
        <StageTag status={stage.status} />
      </Space>
      <div className="stage-meta">
        <span>{stage.departmentName}{stage.departmentLocation ? ` · ${stage.departmentLocation}` : ''}</span>
        {stage.tokenNumber && <span>Token <b>{stage.tokenNumber}</b></span>}
        {stage.counterName && stage.status !== 'COMPLETED' && <span>Counter: {stage.counterName}</span>}
        {stage.status === 'WAITING' && (
          <span>
            Position #{stage.queuePosition ?? '—'} · ETA {stage.estimatedWaitMinutes != null ? fmtMinutes(stage.estimatedWaitMinutes) : 'when a counter opens'}
          </span>
        )}
        {stage.completedAt && <span>Done at {fmtTime(stage.completedAt)}{stage.servedByName ? ` by ${stage.servedByName}` : ''}</span>}
        {stage.referral && <Tag color="geekblue" style={{ marginTop: 4 }}>Added by referral</Tag>}
        {stage.statusReason && stage.status !== 'COMPLETED' && <Typography.Text type="secondary">{stage.statusReason}</Typography.Text>}
      </div>
    </div>
  );
}

/** Visual journey map: dependency levels left-to-right, parallel stages stacked. */
export function JourneyFlow({ journey }: { journey: Journey }) {
  const levels = stageLevels(journey.stages);
  return (
    <div className="journey-flow">
      {levels.map((lvl, i) => (
        <div className="journey-flow-col" key={i}>
          {i > 0 && <ArrowRightOutlined className="journey-flow-arrow" />}
          <div className="journey-flow-stack">
            {lvl.map((s) => <StageCard key={s.id} stage={s} />)}
          </div>
        </div>
      ))}
    </div>
  );
}

/** "Where do I go now" banner for the customer. */
export function NextActionBanner({ journey }: { journey: Journey }) {
  const s = journey.currentStage;
  if (journey.status !== 'ACTIVE' || !s) return null;
  if (s.status === 'CALLED') {
    return (
      <Alert type="warning" showIcon className="pulse"
        message={<span>It's your turn! Token <b>{s.tokenNumber}</b> — go to <b>{s.counterName}</b></span>}
        description={`${s.departmentName}${s.departmentLocation ? ', ' + s.departmentLocation : ''}`} />
    );
  }
  if (s.status === 'IN_SERVICE') {
    return <Alert type="info" showIcon message={`You are being served at ${s.counterName} (${s.departmentName}).`} />;
  }
  if (s.status === 'NO_SHOW') {
    return <Alert type="error" showIcon message={`You missed your call for ${s.tokenNumber} at ${s.departmentName}.`}
      description="Use 'Rejoin queue' below to get back in line." />;
  }
  return (
    <Alert type="info" showIcon
      message={<span>Next: <b>{s.serviceName}</b> at <b>{s.departmentName}</b> — token <b>{s.tokenNumber}</b></span>}
      description={
        <span>
          {s.departmentLocation && <>Location: {s.departmentLocation}. </>}
          Position #{s.queuePosition ?? '—'}{s.counterName ? ` for ${s.counterName}` : ''}.{' '}
          Estimated wait: {s.estimatedWaitMinutes != null ? fmtMinutes(s.estimatedWaitMinutes) : 'counters are currently closed'}.
        </span>
      } />
  );
}

export function JourneyCard({ journey, extra }: { journey: Journey; extra?: React.ReactNode }) {
  return (
    <Card
      title={<Space wrap><span>{journey.workflowName}</span><Typography.Text type="secondary" copyable>{journey.referenceNo}</Typography.Text></Space>}
      extra={extra}
    >
      <Space direction="vertical" size="middle" style={{ width: '100%' }}>
        <NextActionBanner journey={journey} />
        <Space wrap size="large">
          <Tooltip title="Stages completed">
            <Progress type="circle" size={64} percent={journey.progressPercent} />
          </Tooltip>
          <div>
            <Typography.Text type="secondary">Estimated time remaining</Typography.Text>
            <Typography.Title level={4} style={{ margin: 0 }}>
              {journey.status === 'ACTIVE' ? fmtMinutes(journey.estimatedRemainingMinutes) : '—'}
            </Typography.Title>
          </div>
        </Space>
        <JourneyFlow journey={journey} />
      </Space>
    </Card>
  );
}
