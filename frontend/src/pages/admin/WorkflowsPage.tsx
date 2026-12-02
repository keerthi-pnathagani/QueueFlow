import { ArrowRightOutlined, DeleteOutlined, EditOutlined, PlusOutlined } from '@ant-design/icons';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import {
  Alert, App, Button, Card, Col, Drawer, Empty, Form, Input, InputNumber, Row, Select, Space, Table, Tag, Typography,
} from 'antd';
import { useMemo, useState } from 'react';
import { masterApi } from '../../api/api';
import { errorMessage } from '../../api/client';
import type { Service, StepRequest, Workflow } from '../../api/types';
import { fmtMinutes, PageHeader } from '../../components/common';
import { ActiveSwitch } from '../../components/crud';

interface DraftStep extends StepRequest {}

/** Dependency levels of the draft graph, or null if it contains a cycle. */
function levelsOf(steps: DraftStep[]): DraftStep[][] | null {
  const byKey = new Map(steps.map((s) => [s.key, s]));
  const memo = new Map<string, number>();
  const visiting = new Set<string>();
  let cyclic = false;
  const depth = (s: DraftStep): number => {
    if (memo.has(s.key)) return memo.get(s.key)!;
    if (visiting.has(s.key)) { cyclic = true; return 0; }
    visiting.add(s.key);
    const d = s.prerequisiteKeys.length ? Math.max(...s.prerequisiteKeys.map((k) => (byKey.has(k) ? depth(byKey.get(k)!) + 1 : 0))) : 0;
    visiting.delete(s.key);
    memo.set(s.key, d);
    return d;
  };
  steps.forEach(depth);
  if (cyclic) return null;
  const levels: DraftStep[][] = [];
  steps.forEach((s) => (levels[memo.get(s.key)!] ??= []).push(s));
  return levels.filter(Boolean);
}

function GraphPreview({ steps, services }: { steps: DraftStep[]; services: Map<number, Service> }) {
  const levels = levelsOf(steps.filter((s) => s.serviceId));
  if (!steps.length) return <Empty description="Add steps to see the journey" image={Empty.PRESENTED_IMAGE_SIMPLE} />;
  if (!levels) return <Alert type="error" showIcon message="The prerequisites form a cycle — a step cannot (indirectly) depend on itself." />;
  return (
    <div className="journey-flow">
      {levels.map((lvl, i) => (
        <div className="journey-flow-col" key={i}>
          {i > 0 && <ArrowRightOutlined className="journey-flow-arrow" />}
          <div className="journey-flow-stack">
            {lvl.map((s) => {
              const svc = services.get(s.serviceId);
              return (
                <div className="stage-card" key={s.key} style={{ width: 190 }}>
                  <b>{svc?.name ?? '—'}</b>
                  <div className="stage-meta"><span>{svc?.departmentName}</span><span>{svc?.avgServiceMinutes} min</span></div>
                </div>
              );
            })}
          </div>
        </div>
      ))}
    </div>
  );
}

export default function WorkflowsPage() {
  const qc = useQueryClient();
  const { message } = App.useApp();
  const [form] = Form.useForm();
  const [open, setOpen] = useState(false);
  const [editing, setEditing] = useState<Workflow | null>(null);
  const [steps, setSteps] = useState<DraftStep[]>([]);
  const [seq, setSeq] = useState(1);
  const { data, isLoading } = useQuery({ queryKey: ['workflows', 'all'], queryFn: () => masterApi.workflows() });
  const { data: services } = useQuery({ queryKey: ['services', 'active'], queryFn: () => masterApi.services(undefined, true) });
  const serviceMap = useMemo(() => new Map((services ?? []).map((s) => [s.id, s])), [services]);

  const save = useMutation({
    mutationFn: (body: object) => (editing ? masterApi.updateWorkflow(editing.id, body) : masterApi.createWorkflow(body)),
    onSuccess: () => { message.success('Workflow saved'); setOpen(false); void qc.invalidateQueries({ queryKey: ['workflows'] }); },
    onError: (e) => message.error(errorMessage(e)),
  });

  const openEditor = (w: Workflow | null) => {
    setEditing(w);
    form.resetFields();
    if (w) {
      form.setFieldsValue({ code: w.code, name: w.name, category: w.category, description: w.description });
      setSteps(w.steps.map((s) => ({ key: s.key, serviceId: s.serviceId, stepOrder: s.stepOrder, prerequisiteKeys: s.prerequisiteKeys })));
    } else {
      setSteps([]);
    }
    setOpen(true);
  };

  const addStep = () => {
    const key = `new${seq}`;
    setSeq(seq + 1);
    const last = steps[steps.length - 1];
    setSteps([...steps, { key, serviceId: 0, stepOrder: (last?.stepOrder ?? 0) + 1, prerequisiteKeys: last ? [last.key] : [] }]);
  };
  const update = (key: string, patch: Partial<DraftStep>) => setSteps(steps.map((s) => (s.key === key ? { ...s, ...patch } : s)));
  const remove = (key: string) => setSteps(steps.filter((s) => s.key !== key)
    .map((s) => ({ ...s, prerequisiteKeys: s.prerequisiteKeys.filter((k) => k !== key) })));
  const label = (key: string) => {
    const s = steps.find((x) => x.key === key);
    return s ? `${s.stepOrder}. ${serviceMap.get(s.serviceId)?.name ?? '(choose service)'}` : key;
  };

  const submit = () => form.validateFields().then((v) => {
    if (!steps.length) return message.warning('Add at least one step');
    if (steps.some((s) => !s.serviceId)) return message.warning('Choose a service for every step');
    if (!levelsOf(steps)) return message.error('The prerequisites form a cycle');
    save.mutate({ ...v, code: v.code.toUpperCase(), steps });
  });

  return (
    <>
      <PageHeader title="Service workflows" subtitle="Journeys across departments: which steps, in what order, and which can happen in parallel"
        extra={<Button type="primary" icon={<PlusOutlined />} onClick={() => openEditor(null)}>New workflow</Button>} />
      <Card>
        <Table<Workflow>
          rowKey="id" loading={isLoading} dataSource={data} scroll={{ x: 1000 }} pagination={false}
          expandable={{ expandedRowRender: (w) => <GraphPreview services={serviceMap} steps={w.steps.map((s) => ({ key: s.key, serviceId: s.serviceId, stepOrder: s.stepOrder, prerequisiteKeys: s.prerequisiteKeys }))} /> }}
          columns={[
            { title: 'Code', dataIndex: 'code', render: (c) => <b>{c}</b> },
            { title: 'Name', dataIndex: 'name' },
            { title: 'Category', dataIndex: 'category', render: (c) => <Tag>{c}</Tag> },
            { title: 'Departments', render: (_, w) => <Space wrap size={4}>{[...new Set(w.steps.map((s) => s.departmentCode))].map((d) => <Tag color="blue" key={d}>{d}</Tag>)}</Space> },
            { title: 'Steps', render: (_, w) => w.steps.length },
            { title: 'Min. duration', dataIndex: 'estimatedMinutes', render: fmtMinutes },
            { title: 'Active', dataIndex: 'active', render: (a, w) => <ActiveSwitch active={a} what="workflow" onChange={(v) => masterApi.setWorkflowActive(w.id, v)} /> },
            { title: '', width: 60, render: (_, w) => <Button type="text" icon={<EditOutlined />} aria-label="Edit" onClick={() => openEditor(w)} /> },
          ]}
        />
      </Card>

      <Drawer open={open} onClose={() => setOpen(false)} width={Math.min(980, window.innerWidth)} title={`${editing ? 'Edit' : 'New'} workflow`}
        extra={<Button type="primary" loading={save.isPending} onClick={submit}>Save workflow</Button>}>
        {editing && <Alert type="info" showIcon style={{ marginBottom: 16 }} message="Changes apply to new requests. Journeys already in progress keep their original steps." />}
        <Form form={form} layout="vertical">
          <Row gutter={12}>
            <Col xs={24} md={6}><Form.Item name="code" label="Code" rules={[{ required: true, max: 30, pattern: /^[A-Za-z0-9_-]+$/, message: 'Letters, digits, _ -' }]}><Input /></Form.Item></Col>
            <Col xs={24} md={12}><Form.Item name="name" label="Name" rules={[{ required: true, max: 120 }]}><Input /></Form.Item></Col>
            <Col xs={24} md={6}><Form.Item name="category" label="Category"><Input placeholder="Diagnostics" /></Form.Item></Col>
          </Row>
          <Form.Item name="description" label="Description (shown to customers)"><Input.TextArea rows={2} maxLength={500} /></Form.Item>
        </Form>
        <Typography.Title level={5}>Steps</Typography.Title>
        <Typography.Paragraph type="secondary">
          Each step opens when all of its prerequisites are finished. Steps that share prerequisites run in parallel.
        </Typography.Paragraph>
        <Space direction="vertical" style={{ width: '100%' }}>
          {steps.map((s) => (
            <div className="wf-step" key={s.key}>
              <Row gutter={8} align="middle">
                <Col xs={6} md={3}><InputNumber min={1} value={s.stepOrder} onChange={(v) => update(s.key, { stepOrder: v ?? 1 })} style={{ width: '100%' }} aria-label="Order" /></Col>
                <Col xs={18} md={9}>
                  <Select style={{ width: '100%' }} placeholder="Service" showSearch optionFilterProp="label" value={s.serviceId || undefined}
                    onChange={(v) => update(s.key, { serviceId: v })}
                    options={(services ?? []).map((x) => ({ value: x.id, label: `${x.name} — ${x.departmentCode}` }))} />
                </Col>
                <Col xs={20} md={11}>
                  <Select mode="multiple" style={{ width: '100%' }} placeholder="Starts after… (none = first step)" value={s.prerequisiteKeys}
                    onChange={(v) => update(s.key, { prerequisiteKeys: v })}
                    options={steps.filter((o) => o.key !== s.key).map((o) => ({ value: o.key, label: label(o.key) }))} />
                </Col>
                <Col xs={4} md={1}><Button danger type="text" icon={<DeleteOutlined />} onClick={() => remove(s.key)} aria-label="Remove step" /></Col>
              </Row>
            </div>
          ))}
          <Button icon={<PlusOutlined />} onClick={addStep} block type="dashed">Add step</Button>
        </Space>
        <Typography.Title level={5} style={{ marginTop: 24 }}>Preview</Typography.Title>
        <GraphPreview steps={steps} services={serviceMap} />
      </Drawer>
    </>
  );
}
