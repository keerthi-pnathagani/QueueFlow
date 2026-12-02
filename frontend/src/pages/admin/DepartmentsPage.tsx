import { EditOutlined, PlusOutlined } from '@ant-design/icons';
import { useQuery } from '@tanstack/react-query';
import { Button, Card, Col, Form, Input, Row, Table, TimePicker } from 'antd';
import dayjs from 'dayjs';
import { masterApi } from '../../api/api';
import type { Department } from '../../api/types';
import { PageHeader } from '../../components/common';
import { ActiveSwitch, EditorModal, useEditor } from '../../components/crud';

const toPayload = (v: any) => ({
  ...v,
  code: v.code?.toUpperCase(),
  openTime: v.openTime ? v.openTime.format('HH:mm:ss') : null,
  closeTime: v.closeTime ? v.closeTime.format('HH:mm:ss') : null,
});

export default function DepartmentsPage() {
  const { data, isLoading } = useQuery({ queryKey: ['departments'], queryFn: () => masterApi.departments() });
  const editor = useEditor<Department>([['departments'], ['live']], (v, e) =>
    e ? masterApi.updateDepartment(e.id, toPayload(v)) : masterApi.createDepartment(toPayload(v)));

  return (
    <>
      <PageHeader title="Departments" subtitle="Service areas of the organisation"
        extra={<Button type="primary" icon={<PlusOutlined />} onClick={() => editor.create()}>New department</Button>} />
      <Card>
        <Table<Department>
          rowKey="id" loading={isLoading} dataSource={data} scroll={{ x: 900 }} pagination={false}
          columns={[
            { title: 'Code', dataIndex: 'code', width: 90, render: (c) => <b>{c}</b> },
            { title: 'Name', dataIndex: 'name' },
            { title: 'Location', dataIndex: 'location' },
            { title: 'Hours', render: (_, d) => d.openTime ? `${d.openTime.slice(0, 5)} – ${d.closeTime?.slice(0, 5)}` : '—' },
            { title: 'Services', dataIndex: 'serviceCount', width: 90 },
            { title: 'Counters', render: (_, d) => `${d.openCounterCount} open / ${d.counterCount}`, width: 130 },
            { title: 'Active', dataIndex: 'active', width: 80, render: (a, d) => <ActiveSwitch active={a} what="department" onChange={(v) => masterApi.setDepartmentActive(d.id, v)} /> },
            {
              title: '', width: 60, render: (_, d) => <Button type="text" icon={<EditOutlined />} aria-label="Edit"
                onClick={() => editor.edit(d, { ...d, openTime: d.openTime ? dayjs(d.openTime, 'HH:mm:ss') : null, closeTime: d.closeTime ? dayjs(d.closeTime, 'HH:mm:ss') : null })} />,
            },
          ]}
        />
      </Card>
      <EditorModal editor={editor} title="department">
        <Row gutter={12}>
          <Col span={8}><Form.Item name="code" label="Code" rules={[{ required: true, max: 10, pattern: /^[A-Za-z0-9]+$/, message: 'Letters/digits, max 10' }]}><Input placeholder="LAB" /></Form.Item></Col>
          <Col span={16}><Form.Item name="name" label="Name" rules={[{ required: true, max: 100 }]}><Input /></Form.Item></Col>
        </Row>
        <Form.Item name="location" label="Location"><Input placeholder="Ground floor, Block B" /></Form.Item>
        <Form.Item name="description" label="Description"><Input.TextArea rows={2} maxLength={500} /></Form.Item>
        <Row gutter={12}>
          <Col span={12}><Form.Item name="openTime" label="Opens"><TimePicker format="HH:mm" style={{ width: '100%' }} /></Form.Item></Col>
          <Col span={12}><Form.Item name="closeTime" label="Closes"><TimePicker format="HH:mm" style={{ width: '100%' }} /></Form.Item></Col>
        </Row>
      </EditorModal>
    </>
  );
}
