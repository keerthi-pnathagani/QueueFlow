import { useQuery } from '@tanstack/react-query';
import { Card, Input, Progress, Table } from 'antd';
import { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { journeyApi } from '../../api/api';
import type { JourneySummary } from '../../api/types';
import { fmtDateTime, JourneyTag, PageHeader, PriorityTag } from '../../components/common';

export default function JourneyLookupPage() {
  const navigate = useNavigate();
  const [q, setQ] = useState('');
  const { data, isFetching } = useQuery({
    queryKey: ['live', 'lookup', q],
    queryFn: () => journeyApi.search({ q: q || undefined, status: q ? undefined : 'ACTIVE', size: 50 }),
  });
  return (
    <>
      <PageHeader title="Journey lookup" subtitle="Find a customer's request by reference, name or phone"
        extra={<Input.Search placeholder="QF-… / name / phone" allowClear enterButton onSearch={setQ} style={{ width: 320 }} />} />
      <Card title={q ? `Results for “${q}”` : 'Active journeys'}>
        <Table<JourneySummary>
          rowKey="id" loading={isFetching} dataSource={data?.content} scroll={{ x: 900 }} pagination={false}
          onRow={(r) => ({ onClick: () => navigate(`/journeys/${r.id}`), style: { cursor: 'pointer' } })}
          columns={[
            { title: 'Reference', dataIndex: 'referenceNo' },
            { title: 'Customer', dataIndex: 'customerName' },
            { title: 'Phone', dataIndex: 'customerPhone' },
            { title: 'Service', dataIndex: 'workflowName' },
            { title: 'Priority', dataIndex: 'priority', render: (p) => <PriorityTag priority={p} /> },
            { title: 'Status', dataIndex: 'status', render: (s) => <JourneyTag status={s} /> },
            { title: 'Currently', dataIndex: 'currentLocation', render: (c) => c ?? '—' },
            { title: 'Progress', dataIndex: 'progressPercent', width: 140, render: (p) => <Progress percent={p} size="small" /> },
            { title: 'Started', dataIndex: 'createdAt', render: fmtDateTime },
          ]}
        />
      </Card>
    </>
  );
}
