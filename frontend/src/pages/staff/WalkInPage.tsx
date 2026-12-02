import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Alert, App, AutoComplete, Button, Card, Col, Form, Input, Radio, Result, Row, Select, Space, Typography } from 'antd';
import { useState } from 'react';
import { useNavigate } from 'react-router-dom';
import { journeyApi, masterApi, userApi } from '../../api/api';
import { errorMessage } from '../../api/client';
import type { CustomerLookup, Journey, Priority } from '../../api/types';
import { PageHeader } from '../../components/common';
import { WorkflowSteps } from '../customer/NewRequestPage';

export default function WalkInPage() {
  const qc = useQueryClient();
  const navigate = useNavigate();
  const { message } = App.useApp();
  const [form] = Form.useForm();
  const [mode, setMode] = useState<'new' | 'existing'>('new');
  const [query, setQuery] = useState('');
  const [customer, setCustomer] = useState<CustomerLookup | null>(null);
  const [created, setCreated] = useState<Journey | null>(null);
  const workflowId = Form.useWatch('workflowId', form);

  const { data: workflows } = useQuery({ queryKey: ['workflows', 'active'], queryFn: () => masterApi.workflows(true) });
  const { data: matches } = useQuery({
    queryKey: ['customers', query], queryFn: () => userApi.customers(query), enabled: query.trim().length >= 2,
  });
  const selected = workflows?.find((w) => w.id === workflowId);

  const create = useMutation({
    mutationFn: (v: { workflowId: number; priority: Priority; notes?: string; fullName?: string; phone?: string; email?: string }) =>
      journeyApi.walkIn({
        workflowId: v.workflowId, priority: v.priority, notes: v.notes,
        customerId: mode === 'existing' ? customer?.id : undefined,
        newCustomer: mode === 'new' ? { fullName: v.fullName, phone: v.phone, email: v.email || undefined } : undefined,
      }),
    onSuccess: (j) => {
      setCreated(j);
      void qc.invalidateQueries({ queryKey: ['live'] });
    },
    onError: (e) => message.error(errorMessage(e)),
  });

  if (created) {
    return (
      <Result status="success" title={`Token ${created.currentStage?.tokenNumber ?? ''}`}
        subTitle={<>Request <b>{created.referenceNo}</b> for {created.customerName}: {created.workflowName}.<br />
          First stop: <b>{created.currentStage?.departmentName}</b> {created.currentStage?.departmentLocation && `(${created.currentStage.departmentLocation})`}
          {created.currentStage?.counterName && <> — {created.currentStage.counterName}</>}</>}
        extra={[
          <Button type="primary" key="again" onClick={() => { setCreated(null); setCustomer(null); form.resetFields(); }}>Register another</Button>,
          <Button key="view" onClick={() => navigate(`/journeys/${created.id}`)}>View journey</Button>,
        ]} />
    );
  }

  return (
    <>
      <PageHeader title="Walk-in registration" subtitle="Register a visitor at the front desk and issue their first token" />
      <Row gutter={[16, 16]}>
        <Col xs={24} lg={14}>
          <Card>
            <Form form={form} layout="vertical" initialValues={{ priority: 'NORMAL' }}
              onFinish={(v) => {
                if (mode === 'existing' && !customer) { message.warning('Select a customer'); return; }
                create.mutate(v);
              }}>
              <Form.Item label="Customer">
                <Radio.Group value={mode} onChange={(e) => setMode(e.target.value)} optionType="button"
                  options={[{ value: 'new', label: 'New visitor' }, { value: 'existing', label: 'Existing customer' }]} />
              </Form.Item>
              {mode === 'existing' ? (
                <Form.Item label="Search by name, email or phone" required>
                  <AutoComplete
                    value={query} onChange={(v) => { setQuery(v); setCustomer(null); }}
                    options={(matches ?? []).map((c) => ({ value: String(c.id), label: `${c.fullName} · ${c.phone ?? c.email}` }))}
                    onSelect={(id: string) => {
                      const c = matches?.find((m) => String(m.id) === id) ?? null;
                      setCustomer(c);
                      setQuery(c ? c.fullName : '');
                    }}
                    placeholder="Type at least 2 characters"
                  />
                  {customer && <Alert style={{ marginTop: 8 }} type="success" showIcon message={`${customer.fullName} — ${customer.email}`} />}
                </Form.Item>
              ) : (
                <Row gutter={12}>
                  <Col xs={24} md={12}><Form.Item name="fullName" label="Full name" rules={[{ required: true }]}><Input /></Form.Item></Col>
                  <Col xs={24} md={12}><Form.Item name="phone" label="Mobile" rules={[{ pattern: /^[+0-9][0-9 -]{6,19}$/, message: 'Invalid phone' }]}><Input /></Form.Item></Col>
                  <Col xs={24}><Form.Item name="email" label="Email (optional)" rules={[{ type: 'email' }]}><Input /></Form.Item></Col>
                </Row>
              )}
              <Form.Item name="workflowId" label="Service required" rules={[{ required: true }]}>
                <Select showSearch optionFilterProp="label" placeholder="Select service"
                  options={(workflows ?? []).map((w) => ({ value: w.id, label: `${w.name} (${w.category})` }))} />
              </Form.Item>
              <Form.Item name="priority" label="Priority" extra="Priority: seniors, pregnant women, persons with disabilities. Emergency is served first.">
                <Radio.Group options={[{ value: 'NORMAL', label: 'Normal' }, { value: 'PRIORITY', label: 'Priority' }, { value: 'EMERGENCY', label: 'Emergency' }]} />
              </Form.Item>
              <Form.Item name="notes" label="Notes"><Input.TextArea rows={2} maxLength={500} /></Form.Item>
              <Button type="primary" htmlType="submit" loading={create.isPending} size="large">Register & issue token</Button>
            </Form>
          </Card>
        </Col>
        <Col xs={24} lg={10}>
          <Card title="Journey preview">
            {selected ? (
              <Space direction="vertical">
                <Typography.Text type="secondary">{selected.description}</Typography.Text>
                <WorkflowSteps workflow={selected} />
              </Space>
            ) : <Typography.Text type="secondary">Select a service to see the departments the visitor will go through.</Typography.Text>}
          </Card>
        </Col>
      </Row>
    </>
  );
}
