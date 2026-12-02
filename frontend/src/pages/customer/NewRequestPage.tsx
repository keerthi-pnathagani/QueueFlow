import { ClockCircleOutlined } from '@ant-design/icons';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { App, Card, Col, Empty, Input, Modal, Row, Skeleton, Space, Tag, Timeline, Typography } from 'antd';
import { useMemo, useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { journeyApi, masterApi } from '../../api/api';
import { errorMessage } from '../../api/client';
import type { Workflow } from '../../api/types';
import { fmtMinutes, PageHeader } from '../../components/common';

export function WorkflowSteps({ workflow }: { workflow: Workflow }) {
  const byKey = new Map(workflow.steps.map((s) => [s.key, s]));
  return (
    <Timeline
      items={[...workflow.steps].sort((a, b) => a.stepOrder - b.stepOrder).map((s) => ({
        children: (
          <div>
            <b>{s.serviceName}</b> <Typography.Text type="secondary">— {s.departmentName}</Typography.Text>
            {s.prerequisiteKeys.length > 1 && (
              <div><Typography.Text type="secondary" style={{ fontSize: 12 }}>
                after {s.prerequisiteKeys.map((k) => byKey.get(k)?.serviceName).join(' + ')}
              </Typography.Text></div>
            )}
          </div>
        ),
      }))}
    />
  );
}

export default function NewRequestPage() {
  const navigate = useNavigate();
  const qc = useQueryClient();
  const { message } = App.useApp();
  const [selected, setSelected] = useState<Workflow | null>(null);
  const [notes, setNotes] = useState('');
  const [filter, setFilter] = useState('');
  const { data, isLoading } = useQuery({ queryKey: ['workflows', 'active'], queryFn: () => masterApi.workflows(true) });

  const grouped = useMemo(() => {
    const m = new Map<string, Workflow[]>();
    (data ?? [])
      .filter((w) => !filter || w.name.toLowerCase().includes(filter.toLowerCase()) || w.description?.toLowerCase().includes(filter.toLowerCase()))
      .forEach((w) => m.set(w.category ?? 'General', [...(m.get(w.category ?? 'General') ?? []), w]));
    return [...m.entries()];
  }, [data, filter]);

  const start = useMutation({
    mutationFn: () => journeyApi.start(selected!.id, notes || undefined),
    onSuccess: (j) => {
      message.success(`Request ${j.referenceNo} created — your first token is ${j.currentStage?.tokenNumber ?? 'on its way'}`);
      void qc.invalidateQueries({ queryKey: ['live'] });
      navigate('/my');
    },
    onError: (e) => message.error(errorMessage(e)),
  });

  return (
    <>
      <PageHeader title="New service request" subtitle="Choose what you need. We'll guide you through every department."
        extra={<Input.Search placeholder="Search services" allowClear onChange={(e) => setFilter(e.target.value)} style={{ width: 260 }} />} />
      {isLoading ? <Skeleton active /> : grouped.length === 0 ? <Empty description="No services available" /> : grouped.map(([cat, list]) => (
        <div key={cat} style={{ marginBottom: 24 }}>
          <Typography.Title level={5} type="secondary">{cat}</Typography.Title>
          <Row gutter={[16, 16]}>
            {list.map((w) => (
              <Col xs={24} md={12} xl={8} key={w.id}>
                <Card hoverable onClick={() => { setSelected(w); setNotes(''); }} style={{ height: '100%' }}>
                  <Typography.Title level={5} style={{ marginTop: 0 }}>{w.name}</Typography.Title>
                  <Typography.Paragraph type="secondary" ellipsis={{ rows: 2 }}>{w.description}</Typography.Paragraph>
                  <Space wrap>
                    <Tag icon={<ClockCircleOutlined />}>≈ {fmtMinutes(w.estimatedMinutes)} service time</Tag>
                    <Tag>{w.steps.length} steps</Tag>
                    {[...new Set(w.steps.map((s) => s.departmentCode))].map((d) => <Tag color="blue" key={d}>{d}</Tag>)}
                  </Space>
                </Card>
              </Col>
            ))}
          </Row>
        </div>
      ))}
      <Modal open={!!selected} title={selected?.name} onCancel={() => setSelected(null)}
        okText="Confirm & get token" onOk={() => start.mutate()} confirmLoading={start.isPending}>
        {selected && (
          <>
            <Typography.Paragraph>{selected.description}</Typography.Paragraph>
            <Typography.Text strong>Your journey</Typography.Text>
            <div style={{ marginTop: 12 }}><WorkflowSteps workflow={selected} /></div>
            <Input.TextArea placeholder="Anything we should know? (optional)" maxLength={500} rows={2}
              value={notes} onChange={(e) => setNotes(e.target.value)} />
          </>
        )}
      </Modal>
    </>
  );
}
