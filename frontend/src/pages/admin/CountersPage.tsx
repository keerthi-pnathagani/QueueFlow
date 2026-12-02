import { EditOutlined, PlusOutlined } from '@ant-design/icons';
import { useQuery } from '@tanstack/react-query';
import { Button, Card, Col, Form, Input, Row, Select, Space, Table, Tag } from 'antd';
import { useState } from 'react';
import { masterApi } from '../../api/api';
import type { Counter } from '../../api/types';
import { CounterStatusTag, PageHeader } from '../../components/common';
import { ActiveSwitch, EditorModal, useEditor } from '../../components/crud';

export default function CountersPage() {
  const [dept, setDept] = useState<number | undefined>();
  const { data: departments } = useQuery({ queryKey: ['departments'], queryFn: () => masterApi.departments() });
  const { data: services } = useQuery({ queryKey: ['services', 'all'], queryFn: () => masterApi.services() });
  const { data, isLoading } = useQuery({ queryKey: ['live', 'counters-admin', dept], queryFn: () => masterApi.counters(dept) });
  const editor = useEditor<Counter>([['live'], ['departments']], (v, e) =>
    e ? masterApi.updateCounter(e.id, v) : masterApi.createCounter(v));
  const formDept = Form.useWatch('departmentId', editor.form);
  const deptOptions = (departments ?? []).map((d) => ({ value: d.id, label: `${d.code} — ${d.name}` }));

  return (
    <>
      <PageHeader title="Counters" subtitle="Service points. Restrict a counter to specific services, or leave empty to serve all."
        extra={<>
          <Select allowClear placeholder="All departments" style={{ width: 240 }} value={dept} onChange={setDept} options={deptOptions} />
          <Button type="primary" icon={<PlusOutlined />} onClick={() => editor.create({ departmentId: dept, serviceIds: [] })}>New counter</Button>
        </>} />
      <Card>
        <Table<Counter>
          rowKey="id" loading={isLoading} dataSource={data} scroll={{ x: 900 }} pagination={{ pageSize: 20, hideOnSinglePage: true }}
          columns={[
            { title: 'Department', dataIndex: 'departmentName' },
            { title: 'Code', dataIndex: 'code', render: (c) => <b>{c}</b> },
            { title: 'Name', dataIndex: 'name' },
            { title: 'Serves', dataIndex: 'services', render: (s: Counter['services']) => s.length ? <Space wrap size={4}>{s.map((x) => <Tag key={x.id}>{x.name}</Tag>)}</Space> : <Tag color="blue">All services</Tag> },
            { title: 'Status', dataIndex: 'status', render: (s) => <CounterStatusTag status={s} /> },
            { title: 'Operator', dataIndex: 'operatorName', render: (o) => o ?? '—' },
            { title: 'Active', dataIndex: 'active', width: 80, render: (a, c) => <ActiveSwitch active={a} what="counter" onChange={(v) => masterApi.setCounterActive(c.id, v)} /> },
            { title: '', width: 60, render: (_, c) => <Button type="text" icon={<EditOutlined />} aria-label="Edit" onClick={() => editor.edit(c, { ...c, serviceIds: c.services.map((s) => s.id) })} /> },
          ]}
        />
      </Card>
      <EditorModal editor={editor} title="counter">
        <Form.Item name="departmentId" label="Department" rules={[{ required: true }]}>
          <Select options={deptOptions} disabled={!!editor.editing} onChange={() => editor.form.setFieldValue('serviceIds', [])} />
        </Form.Item>
        <Row gutter={12}>
          <Col span={8}><Form.Item name="code" label="Code" rules={[{ required: true, max: 20 }]}><Input placeholder="C1" /></Form.Item></Col>
          <Col span={16}><Form.Item name="name" label="Display name" rules={[{ required: true, max: 100 }]}><Input placeholder="Counter 1" /></Form.Item></Col>
        </Row>
        <Form.Item name="serviceIds" label="Restrict to services" extra="Leave empty to serve every service of the department.">
          <Select mode="multiple" allowClear
            options={(services ?? []).filter((s) => s.departmentId === formDept).map((s) => ({ value: s.id, label: s.name }))} />
        </Form.Item>
      </EditorModal>
    </>
  );
}
