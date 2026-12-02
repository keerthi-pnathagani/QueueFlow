import { EditOutlined, KeyOutlined, PlusOutlined } from '@ant-design/icons';
import { useQuery } from '@tanstack/react-query';
import { App, Button, Card, Form, Input, Modal, Select, Space, Table, Tag } from 'antd';
import { useState } from 'react';
import { masterApi, userApi } from '../../api/api';
import { errorMessage } from '../../api/client';
import type { Role, User } from '../../api/types';
import { useAuth } from '../../auth/AuthContext';
import { fmtDateTime, PageHeader } from '../../components/common';
import { ActiveSwitch, EditorModal, useEditor } from '../../components/crud';

const ROLE_COLOR: Record<Role, string> = { ADMIN: 'red', STAFF: 'blue', CUSTOMER: 'default' };

export default function UsersPage() {
  const { user: me } = useAuth();
  const { message } = App.useApp();
  const [role, setRole] = useState<Role | undefined>('STAFF');
  const [q, setQ] = useState('');
  const [page, setPage] = useState(0);
  const [resetFor, setResetFor] = useState<User | null>(null);
  const [pw, setPw] = useState('');
  const { data: departments } = useQuery({ queryKey: ['departments'], queryFn: () => masterApi.departments() });
  const { data, isFetching } = useQuery({
    queryKey: ['users', role, q, page], queryFn: () => userApi.search({ role, q: q || undefined, page, size: 20 }),
  });
  const editor = useEditor<User>([['users']], (v, e) => (e ? userApi.update(e.id, v) : userApi.create(v)));
  const formRole = Form.useWatch('role', editor.form);

  return (
    <>
      <PageHeader title="Users & staff" subtitle="Create staff accounts, assign departments, manage access"
        extra={<Button type="primary" icon={<PlusOutlined />} onClick={() => editor.create({ role: 'STAFF' })}>New user</Button>} />
      <Card>
        <Space wrap style={{ marginBottom: 16 }}>
          <Select allowClear placeholder="All roles" style={{ width: 160 }} value={role} onChange={(v) => { setRole(v); setPage(0); }}
            options={[{ value: 'ADMIN', label: 'Admins' }, { value: 'STAFF', label: 'Staff' }, { value: 'CUSTOMER', label: 'Customers' }]} />
          <Input.Search placeholder="Name, email or phone" allowClear onSearch={(v) => { setQ(v); setPage(0); }} style={{ width: 280 }} />
        </Space>
        <Table<User>
          rowKey="id" loading={isFetching} dataSource={data?.content} scroll={{ x: 1000 }}
          pagination={{ current: page + 1, pageSize: 20, total: data?.totalElements, onChange: (p) => setPage(p - 1), showSizeChanger: false }}
          columns={[
            { title: 'Name', dataIndex: 'fullName', render: (n, u) => <>{n}{u.id === me?.id && <Tag style={{ marginLeft: 6 }}>you</Tag>}</> },
            { title: 'Email', dataIndex: 'email' },
            { title: 'Phone', dataIndex: 'phone' },
            { title: 'Role', dataIndex: 'role', render: (r: Role) => <Tag color={ROLE_COLOR[r]}>{r}</Tag> },
            { title: 'Department', dataIndex: 'departmentName', render: (d) => d ?? '—' },
            { title: 'Last login', dataIndex: 'lastLoginAt', render: fmtDateTime },
            { title: 'Active', dataIndex: 'active', render: (a, u) => <ActiveSwitch active={a} what="user" onChange={(v) => userApi.setActive(u.id, v)} /> },
            {
              title: '', width: 100, render: (_, u) => (
                <Space>
                  <Button type="text" icon={<EditOutlined />} aria-label="Edit" onClick={() => editor.edit(u)} />
                  <Button type="text" icon={<KeyOutlined />} aria-label="Reset password" onClick={() => { setResetFor(u); setPw(''); }} />
                </Space>
              ),
            },
          ]}
        />
      </Card>
      <EditorModal editor={editor} title="user">
        <Form.Item name="fullName" label="Full name" rules={[{ required: true, max: 120 }]}><Input /></Form.Item>
        {!editor.editing && <Form.Item name="email" label="Email" rules={[{ required: true, type: 'email' }]}><Input /></Form.Item>}
        <Form.Item name="phone" label="Phone" rules={[{ pattern: /^[+0-9][0-9 -]{6,19}$/, message: 'Invalid phone' }]}><Input /></Form.Item>
        <Form.Item name="role" label="Role" rules={[{ required: true }]}>
          <Select options={[{ value: 'ADMIN', label: 'Administrator' }, { value: 'STAFF', label: 'Staff' }, { value: 'CUSTOMER', label: 'Customer' }]} />
        </Form.Item>
        {formRole === 'STAFF' && (
          <Form.Item name="departmentId" label="Department" rules={[{ required: true }]}>
            <Select options={(departments ?? []).map((d) => ({ value: d.id, label: d.name }))} />
          </Form.Item>
        )}
        {!editor.editing && <Form.Item name="password" label="Initial password" rules={[{ required: true, min: 8 }]}><Input.Password /></Form.Item>}
      </EditorModal>
      <Modal open={!!resetFor} title={`Reset password — ${resetFor?.fullName}`} onCancel={() => setResetFor(null)}
        okButtonProps={{ disabled: pw.length < 8 }}
        onOk={async () => {
          try { await userApi.resetPassword(resetFor!.id, pw); message.success('Password reset'); setResetFor(null); }
          catch (e) { message.error(errorMessage(e)); }
        }}>
        <Input.Password placeholder="New password (min 8 characters)" value={pw} onChange={(e) => setPw(e.target.value)} />
      </Modal>
    </>
  );
}
