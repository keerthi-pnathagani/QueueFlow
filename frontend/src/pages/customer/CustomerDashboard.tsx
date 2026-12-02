import { PlusOutlined, ReloadOutlined } from '@ant-design/icons';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { App, Button, Empty, Popconfirm, Result, Skeleton, Space } from 'antd';
import { useNavigate } from 'react-router-dom';
import { journeyApi, queueApi } from '../../api/api';
import { errorMessage } from '../../api/client';
import type { Journey } from '../../api/types';
import { useAuth } from '../../auth/AuthContext';
import { PageHeader } from '../../components/common';
import { JourneyCard } from '../../components/JourneyTracker';

function JourneyActions({ journey }: { journey: Journey }) {
  const qc = useQueryClient();
  const { message } = App.useApp();
  const missed = journey.stages.find((s) => s.status === 'NO_SHOW');
  const cancel = useMutation({
    mutationFn: () => journeyApi.cancel(journey.id),
    onSuccess: () => { message.success('Request cancelled'); void qc.invalidateQueries({ queryKey: ['live'] }); },
    onError: (e) => message.error(errorMessage(e)),
  });
  const requeue = useMutation({
    mutationFn: (stageId: number) => queueApi.requeue(stageId),
    onSuccess: () => { message.success('You are back in the queue'); void qc.invalidateQueries({ queryKey: ['live'] }); },
    onError: (e) => message.error(errorMessage(e)),
  });
  return (
    <Space>
      {missed && <Button type="primary" loading={requeue.isPending} onClick={() => requeue.mutate(missed.id)}>Rejoin queue</Button>}
      <Popconfirm title="Cancel this request?" description="You will leave all queues for this visit."
        okText="Cancel request" okButtonProps={{ danger: true }} cancelText="Keep" onConfirm={() => cancel.mutate()}>
        <Button danger loading={cancel.isPending}>Cancel</Button>
      </Popconfirm>
    </Space>
  );
}

export default function CustomerDashboard() {
  const { user } = useAuth();
  const navigate = useNavigate();
  const { data, isLoading, isError, error, refetch, isFetching } = useQuery({
    queryKey: ['live', 'my-journeys'],
    queryFn: journeyApi.myActive,
    refetchInterval: 30000,
  });

  return (
    <>
      <PageHeader
        title={`Hello, ${user?.fullName?.split(' ')[0] ?? ''}`}
        subtitle="Track your visit live. This page updates automatically."
        extra={<>
          <Button icon={<ReloadOutlined />} onClick={() => refetch()} loading={isFetching}>Refresh</Button>
          <Button type="primary" icon={<PlusOutlined />} onClick={() => navigate('/my/new')}>New request</Button>
        </>}
      />
      {isLoading ? <Skeleton active paragraph={{ rows: 6 }} /> : isError ? (
        <Result status="error" title="Could not load your journeys" subTitle={errorMessage(error)} />
      ) : !data?.length ? (
        <Empty description="You have no active service requests" style={{ padding: 48, background: '#fff', borderRadius: 12 }}>
          <Button type="primary" onClick={() => navigate('/my/new')}>Start a service request</Button>
        </Empty>
      ) : (
        <Space direction="vertical" size="large" style={{ width: '100%' }}>
          {data.map((j) => <JourneyCard key={j.id} journey={j} extra={<JourneyActions journey={j} />} />)}
        </Space>
      )}
    </>
  );
}
