import { EditOutlined, PlusOutlined } from '@ant-design/icons';
import { useQuery } from '@tanstack/react-query';
import { Button, Card, Col, Form, Input, InputNumber, Row, Select, Table } from 'antd';
import { useState } from 'react';
import { masterApi } from '../../api/api';
import type { Service } from '../../api/types';
import { PageHeader } from '../../components/common';
import { ActiveSwitch, EditorModal, useEditor } from '../../components/crud';

export default function ServicesPage() {
  const [dept, setDept] = useState<number | undefined>();
  const { data: departments } = useQuery({ queryKey: ['departments'], queryFn: () => masterApi.departments() });
  const { data, isLoading } = useQuery({ queryKey: ['services', 'all', dept], queryFn: () => masterApi.services(dept) });
  const editor = useEditor<Service>([['services'], ['departments']], (v, e) =>
    e ? masterApi.updateService(e.id, v) : masterApi.createService(v));
  const deptOptions = (departments ?? []).map((d) => ({ value: d.id, label: `${d.code} — ${d.name}` }));

  return (
    <>
      <PageHeader title="Services" subtitle="What each department delivers, with expected duration and wait-time target (SLA)"
        extra={<>
          <Select allowClear placeholder="All departments" style={{ width: 240 }} value={dept} onChange={setDept} options={deptOptions} />
          <Button type="primary" icon={<PlusOutlined />} onClick={() => editor.create({ departmentId: dept, avgServiceMinutes: 5, targetWaitMinutes: 15 })}>New service</Button>
        </>} />
      <Card>
        <Table<Service>
          rowKey="id" loading={isLoading} dataSource={data} scroll={{ x: 900 }} pagination={{ pageSize: 20, hideOnSinglePage: true }}
          columns={[
            { title: 'Code', dataIndex: 'code', render: (c) => <b>{c}</b> },
            { title: 'Name', dataIndex: 'name' },
            { title: 'Department', dataIndex: 'departmentName' },
            { title: 'Avg service', dataIndex: 'avgServiceMinutes', render: (m) => `${m} min` },
            { title: 'Wait target', dataIndex: 'targetWaitMinutes', render: (m) => `${m} min` },
            { title: 'Active', dataIndex: 'active', width: 80, render: (a, s) => <ActiveSwitch active={a} what="service" onChange={(v) => masterApi.setServiceActive(s.id, v)} /> },
            { title: '', width: 60, render: (_, s) => <Button type="text" icon={<EditOutlined />} aria-label="Edit" onClick={() => editor.edit(s)} /> },
          ]}
        />
      </Card>
      <EditorModal editor={editor} title="service">
        <Form.Item name="departmentId" label="Department" rules={[{ required: true }]}>
          <Select options={deptOptions} disabled={!!editor.editing} />
        </Form.Item>
        <Row gutter={12}>
          <Col span={9}><Form.Item name="code" label="Code" rules={[{ required: true, max: 20, pattern: /^[A-Za-z0-9-]+$/, message: 'Letters, digits, -' }]}><Input placeholder="LAB-BLOOD" /></Form.Item></Col>
          <Col span={15}><Form.Item name="name" label="Name" rules={[{ required: true, max: 120 }]}><Input /></Form.Item></Col>
        </Row>
        <Form.Item name="description" label="Description"><Input.TextArea rows={2} maxLength={500} /></Form.Item>
        <Row gutter={12}>
          <Col span={12}><Form.Item name="avgServiceMinutes" label="Average service time (min)" rules={[{ required: true }]}><InputNumber min={1} max={480} style={{ width: '100%' }} /></Form.Item></Col>
          <Col span={12}><Form.Item name="targetWaitMinutes" label="Max acceptable wait (min)" rules={[{ required: true }]}><InputNumber min={1} max={480} style={{ width: '100%' }} /></Form.Item></Col>
        </Row>
      </EditorModal>
    </>
  );
}
