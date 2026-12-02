import { useQuery } from '@tanstack/react-query';
import { Card, DatePicker, Input, Select, Space, Table, Tag } from 'antd';
import type { Dayjs } from 'dayjs';
import { useState } from 'react';
import { platformApi } from '../../api/api';
import type { AuditLog } from '../../api/types';
import { fmtDateTime, PageHeader } from '../../components/common';

const ENTITY_TYPES = ['JOURNEY', 'STAGE', 'COUNTER', 'DEPARTMENT', 'SERVICE', 'WORKFLOW', 'USER'];

export default function AuditLogPage() {
  const [entityType, setEntityType] = useState<string | undefined>();
  const [q, setQ] = useState('');
  const [range, setRange] = useState<[Dayjs, Dayjs] | null>(null);
  const [page, setPage] = useState(0);
  const { data, isFetching } = useQuery({
    queryKey: ['live', 'audit', entityType, q, range?.[0]?.toString(), range?.[1]?.toString(), page],
    queryFn: () => platformApi.auditLogs({
      entityType, q: q || undefined, page, size: 25,
      from: range?.[0].format('YYYY-MM-DD'), to: range?.[1].format('YYYY-MM-DD'),
    }),
  });
  return (
    <>
      <PageHeader title="Audit log" subtitle="Every significant action, who did it and when" />
      <Card>
        <Space wrap style={{ marginBottom: 16 }}>
          <Select allowClear placeholder="Entity type" style={{ width: 170 }} value={entityType}
            onChange={(v) => { setEntityType(v); setPage(0); }} options={ENTITY_TYPES.map((t) => ({ value: t, label: t }))} />
          <Input.Search placeholder="Action, user or details" allowClear onSearch={(v) => { setQ(v); setPage(0); }} style={{ width: 280 }} />
          <DatePicker.RangePicker value={range} onChange={(v) => { setRange(v?.[0] && v[1] ? [v[0], v[1]] : null); setPage(0); }} />
        </Space>
        <Table<AuditLog>
          rowKey="id" size="small" loading={isFetching} dataSource={data?.content} scroll={{ x: 900 }}
          pagination={{ current: page + 1, pageSize: 25, total: data?.totalElements, showSizeChanger: false, onChange: (p) => setPage(p - 1) }}
          columns={[
            { title: 'When', dataIndex: 'createdAt', width: 180, render: fmtDateTime },
            { title: 'Who', dataIndex: 'actorName', width: 180 },
            { title: 'Action', dataIndex: 'action', width: 210, render: (a) => <Tag>{a}</Tag> },
            { title: 'Entity', dataIndex: 'entityType', width: 130, render: (t, r) => `${t}${r.entityId ? ' #' + r.entityId : ''}` },
            { title: 'Details', dataIndex: 'details' },
          ]}
        />
      </Card>
    </>
  );
}
