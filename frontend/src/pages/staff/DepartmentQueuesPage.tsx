import { useQuery } from '@tanstack/react-query';
import { Card, Col, Empty, Row, Segmented, Space, Statistic, Table, Tag, Typography } from 'antd';
import { useEffect, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { masterApi, queueApi } from '../../api/api';
import type { QueueTicket } from '../../api/types';
import { useAuth } from '../../auth/AuthContext';
import { fmtTime, LOAD_COLORS, PageHeader, PriorityTag, StageTag } from '../../components/common';

export default function DepartmentQueuesPage() {
  const { user } = useAuth();
  const navigate = useNavigate();
  const [deptId, setDeptId] = useState<number | undefined>(user?.departmentId);
  const { data: departments } = useQuery({ queryKey: ['departments', 'active'], queryFn: () => masterApi.departments(true) });
  const { data: overview } = useQuery({ queryKey: ['live', 'overview'], queryFn: queueApi.overview, refetchInterval: 30000 });
  const { data: tickets, isLoading } = useQuery({
    queryKey: ['live', 'dept-queue', deptId], queryFn: () => queueApi.departmentQueue(deptId!), enabled: !!deptId, refetchInterval: 30000,
  });

  useEffect(() => {
    if (!deptId && departments?.length) setDeptId(departments[0].id);
  }, [departments, deptId]);

  const load = overview?.find((o) => o.departmentId === deptId);

  return (
    <>
      <PageHeader title="Department queues" subtitle="Live view of who is waiting and being served"
        extra={<Segmented value={deptId} onChange={(v) => setDeptId(Number(v))}
          options={(departments ?? []).map((d) => ({ value: d.id, label: d.code }))} />} />
      {load && (
        <Row gutter={[16, 16]} style={{ marginBottom: 16 }}>
          <Col xs={12} md={4}><Card><Statistic title="Waiting" value={load.waiting} /></Card></Col>
          <Col xs={12} md={4}><Card><Statistic title="At counters" value={load.called + load.inService} /></Card></Col>
          <Col xs={12} md={4}><Card><Statistic title="Open counters" value={load.openCounters} suffix={`/ ${load.totalCounters}`} /></Card></Col>
          <Col xs={12} md={4}><Card><Statistic title="Longest wait" value={load.longestWaitMinutes} suffix="min" /></Card></Col>
          <Col xs={12} md={4}><Card><Statistic title="Clears in" value={load.estimatedClearMinutes} suffix="min" /></Card></Col>
          <Col xs={12} md={4}><Card><Statistic title="Load" value={load.loadLevel} valueStyle={{ color: LOAD_COLORS[load.loadLevel] }} /></Card></Col>
        </Row>
      )}
      <Card>
        <Table<QueueTicket>
          rowKey="stageId" loading={isLoading} dataSource={tickets} scroll={{ x: 900 }}
          locale={{ emptyText: <Empty description="Queue is empty" /> }}
          onRow={(r) => ({ onClick: () => navigate(`/journeys/${r.journeyId}`), style: { cursor: 'pointer' } })}
          columns={[
            { title: 'Token', dataIndex: 'tokenNumber', render: (t) => <b>{t}</b> },
            { title: 'Status', dataIndex: 'status', render: (s) => <StageTag status={s} /> },
            { title: 'Priority', dataIndex: 'priority', render: (p) => <PriorityTag priority={p} /> },
            { title: 'Customer', dataIndex: 'customerName' },
            { title: 'Service', dataIndex: 'serviceName' },
            { title: 'Counter', dataIndex: 'counterName', render: (c) => c ?? <Tag>Pool</Tag> },
            { title: 'Pos.', dataIndex: 'position', render: (p) => p || '—' },
            { title: 'Queued', dataIndex: 'queuedAt', render: fmtTime },
            {
              title: 'Waited', dataIndex: 'waitingMinutes',
              render: (m, r) => <Space><Typography.Text type={r.slaBreached ? 'danger' : undefined}>{m} min</Typography.Text>
                {r.busyElsewhere && <Tag color="orange">at another counter</Tag>}</Space>,
            },
          ]}
        />
      </Card>
    </>
  );
}
