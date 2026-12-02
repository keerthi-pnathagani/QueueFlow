import { LockOutlined, MailOutlined } from '@ant-design/icons';
import { Alert, Button, Card, Divider, Form, Input, Space, Typography } from 'antd';
import { useState } from 'react';
import { Link, Navigate, useNavigate, useSearchParams } from 'react-router-dom';
import { authApi } from '../../api/api';
import { errorMessage } from '../../api/client';
import { homePathFor, useAuth } from '../../auth/AuthContext';

const DEMO = [
  { label: 'Admin', email: 'admin@queueflow.local', password: 'Admin@123' },
  { label: 'Staff (Registration)', email: 'anita.sharma@queueflow.local', password: 'Staff@123' },
  { label: 'Staff (Consultation)', email: 'meera.iyer@queueflow.local', password: 'Staff@123' },
  { label: 'Customer', email: 'customer@queueflow.local', password: 'Customer@123' },
];

export function AuthHero() {
  return (
    <div className="auth-hero">
      <h1>QueueFlow</h1>
      <p>Intelligent multi-department service orchestration. One journey, many departments, no guesswork.</p>
      <ul>
        <li>Your whole visit in one live tracker — know where to go next</li>
        <li>Dependencies handled automatically; parallel steps where possible</li>
        <li>Tokens routed to the least-busy counter</li>
        <li>Real-time dashboards for staff and administrators</li>
      </ul>
    </div>
  );
}

export default function LoginPage() {
  const { user, signIn } = useAuth();
  const navigate = useNavigate();
  const [params] = useSearchParams();
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(false);
  const [form] = Form.useForm();

  if (user) return <Navigate to={homePathFor(user.role)} replace />;

  const onFinish = async (v: { email: string; password: string }) => {
    setLoading(true);
    setError(null);
    try {
      const res = await authApi.login(v.email, v.password);
      signIn(res);
      navigate(homePathFor(res.user.role), { replace: true });
    } catch (e) {
      setError(errorMessage(e));
    } finally {
      setLoading(false);
    }
  };

  return (
    <div className="auth-wrap">
      <AuthHero />
      <div className="auth-form">
        <div>
          <Typography.Title level={2} style={{ marginBottom: 4 }}>Sign in</Typography.Title>
          <Typography.Paragraph type="secondary">Welcome back. Sign in to continue.</Typography.Paragraph>
          {params.get('expired') && <Alert type="warning" showIcon message="Your session expired. Please sign in again." style={{ marginBottom: 16 }} />}
          {error && <Alert type="error" showIcon message={error} style={{ marginBottom: 16 }} />}
          <Form form={form} layout="vertical" onFinish={onFinish} requiredMark={false} size="large">
            <Form.Item name="email" label="Email" rules={[{ required: true, type: 'email', message: 'Enter a valid email' }]}>
              <Input prefix={<MailOutlined />} autoComplete="username" placeholder="you@example.com" />
            </Form.Item>
            <Form.Item name="password" label="Password" rules={[{ required: true, message: 'Enter your password' }]}
              extra={<Link to="/forgot-password">Forgot password?</Link>}>
              <Input.Password prefix={<LockOutlined />} autoComplete="current-password" />
            </Form.Item>
            <Button type="primary" htmlType="submit" block loading={loading}>Sign in</Button>
          </Form>
          <Typography.Paragraph style={{ marginTop: 16 }}>
            New here? <Link to="/register">Create a customer account</Link>
          </Typography.Paragraph>
          <Divider plain>Demo accounts</Divider>
          <Card size="small">
            <Space wrap>
              {DEMO.map((d) => (
                <Button key={d.email} size="small" onClick={() => form.setFieldsValue({ email: d.email, password: d.password })}>
                  {d.label}
                </Button>
              ))}
            </Space>
          </Card>
          <Typography.Paragraph type="secondary" style={{ marginTop: 16 }}>
            <Link to="/display" target="_blank">Open the public display board ↗</Link>
          </Typography.Paragraph>
        </div>
      </div>
    </div>
  );
}
