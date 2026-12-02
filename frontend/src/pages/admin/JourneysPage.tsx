import { useQuery } from '@tanstack/react-query';
import { Card, DatePicker, Input, Progress, Select, Space, Table } from 'antd';
import type { Dayjs } from 'dayjs';
import { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { journeyApi } from '../../api/api';
import type { JourneyStatus, JourneySummary } from '../../api/types';
import { fmtDateTime, JourneyTag, PageHeader, PriorityTag } from '../../components/common';

export default function JourneysPage() {
  const navigate = useNavigate();
  const [status, setStatus] = useState<JourneyStatus | undefined>();
  const [q, setQ] = useState('');
  const [range, setRange] = useState<[Dayjs, Dayjs] | null>(null);
  const [page, setPage] = useState(0);
  const [size, setSize] = useState(20);
  const { data, isFetching } = useQuery({
    queryKey: ['live', 'journeys', status, q, range?.[0]?.toString(), range?.[1]?.toString(), page, size],
    queryFn: () => journeyApi.search({
      status, q: q || undefined, page, size,
      from: range?.[0].format('YYYY-MM-DD'), to: range?.[1].format('YYYY-MM-DD'),
    }),
  });
  return (
    <>
      <PageHeader title="All journeys" subtitle="Search every service request" />
      <Card>
        <Space wrap style={{ marginBottom: 16 }}>
          <Input.Search placeholder="Reference, customer or phone" allowClear onSearch={(v) => { setQ(v); setPage(0); }} style={{ width: 280 }} />
          <Select allowClear placeholder="Status" style={{ width: 160 }} value={status} onChange={(v) => { setStatus(v); setPage(0); }}
            options={['ACTIVE', 'COMPLETED', 'CANCELLED', 'EXPIRED'].map((s) => ({ value: s, label: s.charAt(0) + s.slice(1).toLowerCase() }))} />
          <DatePicker.RangePicker value={range} onChange={(v) => { setRange(v?.[0] && v[1] ? [v[0], v[1]] : null); setPage(0); }} />
        </Space>
        <Table<JourneySummary>
          rowKey="id" loading={isFetching} dataSource={data?.content} scroll={{ x: 1000 }}
          onRow={(r) => ({ onClick: () => navigate(`/journeys/${r.id}`), style: { cursor: 'pointer' } })}
          pagination={{
            current: page + 1, pageSize: size, total: data?.totalElements, showSizeChanger: true,
            showTotal: (t) => `${t} journeys`, onChange: (p, s) => { setPage(p - 1); setSize(s); },
          }}
          columns={[
            { title: 'Reference', dataIndex: 'referenceNo' },
            { title: 'Customer', dataIndex: 'customerName' },
            { title: 'Service', dataIndex: 'workflowName' },
            { title: 'Channel', dataIndex: 'channel', render: (c) => (c === 'WALK_IN' ? 'Walk-in' : 'Online') },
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
