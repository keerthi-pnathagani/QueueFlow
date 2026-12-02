import { ArrowLeftOutlined } from '@ant-design/icons';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { App, Button, Card, Descriptions, Popconfirm, Result, Select, Skeleton, Space, Table } from 'antd';
import { useNavigate, useParams } from 'react-router-dom';
import { journeyApi, queueApi } from '../../api/api';
import { errorMessage } from '../../api/client';
import type { Priority, Stage } from '../../api/types';
import { useAuth } from '../../auth/AuthContext';
import { fmtDateTime, fmtTime, JourneyTag, PageHeader, PriorityTag, StageTag } from '../../components/common';
import { JourneyCard } from '../../components/JourneyTracker';

export default function JourneyDetailPage() {
  const { id } = useParams();
  const navigate = useNavigate();
  const { user } = useAuth();
  const qc = useQueryClient();
  const { message } = App.useApp();
  const isStaff = user?.role !== 'CUSTOMER';
  const { data: j, isLoading, isError, error } = useQuery({
    queryKey: ['live', 'journey', id], queryFn: () => journeyApi.get(Number(id)),
  });

  const mutate = useMutation({
    mutationFn: (fn: () => Promise<unknown>) => fn(),
    onSuccess: () => { message.success('Updated'); void qc.invalidateQueries({ queryKey: ['live'] }); },
    onError: (e) => message.error(errorMessage(e)),
  });

  if (isLoading) return <Skeleton active />;
  if (isError || !j) return <Result status="404" title="Journey not found" subTitle={errorMessage(error)} />;

  const active = j.status === 'ACTIVE';
  return (
    <>
      <PageHeader
        title={<Space><Button type="text" icon={<ArrowLeftOutlined />} onClick={() => navigate(-1)} />{j.referenceNo}</Space>}
        subtitle={`${j.workflowName} · ${j.customerName}`}
        extra={active && <>
          {isStaff && (
            <Select<Priority> value={j.priority} style={{ width: 160 }}
              onChange={(p) => mutate.mutate(() => journeyApi.changePriority(j.id, p))}
              options={[{ value: 'NORMAL', label: 'Normal priority' }, { value: 'PRIORITY', label: 'Priority' }, { value: 'EMERGENCY', label: 'Emergency' }]} />
          )}
          <Popconfirm title="Cancel this journey?" okButtonProps={{ danger: true }} onConfirm={() => mutate.mutate(() => journeyApi.cancel(j.id))}>
            <Button danger>Cancel journey</Button>
          </Popconfirm>
        </>}
      />
      <Space direction="vertical" size="large" style={{ width: '100%' }}>
        <Card>
          <Descriptions column={{ xs: 1, md: 3 }} size="small">
            <Descriptions.Item label="Status"><JourneyTag status={j.status} /></Descriptions.Item>
            <Descriptions.Item label="Priority"><PriorityTag priority={j.priority} /></Descriptions.Item>
            <Descriptions.Item label="Channel">{j.channel === 'WALK_IN' ? 'Walk-in' : 'Online'}</Descriptions.Item>
            <Descriptions.Item label="Customer">{j.customerName} {j.customerPhone && `· ${j.customerPhone}`}</Descriptions.Item>
            <Descriptions.Item label="Started">{fmtDateTime(j.createdAt)}</Descriptions.Item>
            <Descriptions.Item label={j.completedAt ? 'Completed' : 'Closed'}>{fmtDateTime(j.completedAt ?? j.cancelledAt)}</Descriptions.Item>
            {j.notes && <Descriptions.Item label="Notes" span={3}>{j.notes}</Descriptions.Item>}
            {j.cancelReason && <Descriptions.Item label="Reason" span={3}>{j.cancelReason}</Descriptions.Item>}
          </Descriptions>
        </Card>
        <JourneyCard journey={j} />
        <Card title="Stage timeline">
          <Table<Stage>
            rowKey="id" size="small" dataSource={j.stages} pagination={false} scroll={{ x: 1000 }}
            columns={[
              { title: 'Service', dataIndex: 'serviceName' },
              { title: 'Department', dataIndex: 'departmentName' },
              { title: 'Token', dataIndex: 'tokenNumber', render: (t) => t ?? '—' },
              { title: 'Status', dataIndex: 'status', render: (s) => <StageTag status={s} /> },
              { title: 'Counter', dataIndex: 'counterName', render: (c) => c ?? '—' },
              { title: 'Queued', dataIndex: 'queuedAt', render: fmtTime },
              { title: 'Called', dataIndex: 'calledAt', render: fmtTime },
              { title: 'Started', dataIndex: 'startedAt', render: fmtTime },
              { title: 'Done', dataIndex: 'completedAt', render: fmtTime },
              { title: 'Served by', dataIndex: 'servedByName', render: (c) => c ?? '—' },
              { title: 'Notes', dataIndex: 'notes', ellipsis: true },
              ...(isStaff && active ? [{
                title: '', render: (_: unknown, s: Stage) => (
                  <Space>
                    {s.status === 'NO_SHOW' && <Button size="small" onClick={() => mutate.mutate(() => queueApi.requeue(s.id))}>Requeue</Button>}
                    {user?.role === 'ADMIN' && !['COMPLETED', 'SKIPPED', 'CANCELLED'].includes(s.status) && (
                      <Popconfirm title="Skip this stage?" onConfirm={() => mutate.mutate(() => queueApi.skip(s.id, 'Skipped by administrator'))}>
                        <Button size="small">Skip</Button>
                      </Popconfirm>
                    )}
                  </Space>
                ),
              }] : []),
            ]}
          />
        </Card>
      </Space>
    </>
  );
}
