import { useQuery } from '@tanstack/react-query';
import { Card, Progress, Table } from 'antd';
import { useNavigate } from 'react-router-dom';
import { journeyApi } from '../../api/api';
import type { JourneySummary } from '../../api/types';
import { fmtDateTime, JourneyTag, PageHeader } from '../../components/common';

export default function HistoryPage() {
  const navigate = useNavigate();
  const { data, isLoading } = useQuery({ queryKey: ['live', 'my-history'], queryFn: journeyApi.myHistory });
  return (
    <>
      <PageHeader title="My history" subtitle="All your service requests" />
      <Card>
        <Table<JourneySummary>
          rowKey="id" loading={isLoading} dataSource={data} scroll={{ x: 700 }}
          onRow={(r) => ({ onClick: () => navigate(`/journeys/${r.id}`), style: { cursor: 'pointer' } })}
          columns={[
            { title: 'Reference', dataIndex: 'referenceNo' },
            { title: 'Service', dataIndex: 'workflowName' },
            { title: 'Status', dataIndex: 'status', render: (s) => <JourneyTag status={s} /> },
            { title: 'Progress', dataIndex: 'progressPercent', width: 160, render: (p) => <Progress percent={p} size="small" /> },
            { title: 'Started', dataIndex: 'createdAt', render: fmtDateTime },
            { title: 'Completed', dataIndex: 'completedAt', render: fmtDateTime },
          ]}
        />
      </Card>
    </>
  );
}
