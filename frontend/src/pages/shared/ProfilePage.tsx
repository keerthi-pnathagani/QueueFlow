import { App, Button, Card, Col, Descriptions, Form, Input, Row, Switch } from 'antd';
import { authApi } from '../../api/api';
import { errorMessage } from '../../api/client';
import { useAuth } from '../../auth/AuthContext';
import { fmtDateTime, PageHeader } from '../../components/common';

export default function ProfilePage() {
  const { user, refreshUser } = useAuth();
  const { message } = App.useApp();
  const [pwForm] = Form.useForm();
  if (!user) return null;
  return (
    <>
      <PageHeader title="My profile" />
      <Row gutter={[16, 16]}>
        <Col xs={24} lg={12}>
          <Card title="Details">
            <Descriptions column={1} size="small" style={{ marginBottom: 16 }}>
              <Descriptions.Item label="Email">{user.email}</Descriptions.Item>
              <Descriptions.Item label="Role">{user.role}</Descriptions.Item>
              {user.departmentName && <Descriptions.Item label="Department">{user.departmentName}</Descriptions.Item>}
              <Descriptions.Item label="Member since">{fmtDateTime(user.createdAt)}</Descriptions.Item>
            </Descriptions>
            <Form layout="vertical" initialValues={{ fullName: user.fullName, phone: user.phone, emailNotifications: user.emailNotifications }}
              onFinish={async (v) => {
                try { await authApi.updateProfile(v); await refreshUser(); message.success('Profile updated'); }
                catch (e) { message.error(errorMessage(e)); }
              }}>
              <Form.Item name="fullName" label="Full name" rules={[{ required: true }]}><Input /></Form.Item>
              <Form.Item name="phone" label="Phone" rules={[{ pattern: /^[+0-9][0-9 -]{6,19}$/, message: 'Invalid phone' }]}><Input /></Form.Item>
              <Form.Item name="emailNotifications" label="Email notifications" valuePropName="checked"
                extra="Visit updates (token issued, your turn, visit complete) and reports. Account and security emails are always sent.">
                <Switch />
              </Form.Item>
              <Button type="primary" htmlType="submit">Save</Button>
            </Form>
          </Card>
        </Col>
        <Col xs={24} lg={12}>
          <Card title="Change password">
            <Form form={pwForm} layout="vertical"
              onFinish={async (v) => {
                try { await authApi.changePassword(v.currentPassword, v.newPassword); pwForm.resetFields(); message.success('Password changed'); }
                catch (e) { message.error(errorMessage(e)); }
              }}>
              <Form.Item name="currentPassword" label="Current password" rules={[{ required: true }]}><Input.Password /></Form.Item>
              <Form.Item name="newPassword" label="New password" rules={[{ required: true, min: 8 }]}><Input.Password /></Form.Item>
              <Button type="primary" htmlType="submit">Change password</Button>
            </Form>
          </Card>
        </Col>
      </Row>
    </>
  );
}
