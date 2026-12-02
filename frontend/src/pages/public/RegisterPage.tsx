import { Alert, Button, Form, Input, Typography } from 'antd';
import { useState } from 'react';
import { Link, Navigate, useNavigate } from 'react-router-dom';
import { authApi } from '../../api/api';
import { errorMessage } from '../../api/client';
import { homePathFor, useAuth } from '../../auth/AuthContext';
import { AuthHero } from './LoginPage';

export default function RegisterPage() {
  const { user, signIn } = useAuth();
  const navigate = useNavigate();
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(false);

  if (user) return <Navigate to={homePathFor(user.role)} replace />;

  const onFinish = async (v: { fullName: string; email: string; phone?: string; password: string }) => {
    setLoading(true);
    setError(null);
    try {
      const res = await authApi.register({ fullName: v.fullName, email: v.email, phone: v.phone, password: v.password });
      signIn(res);
      navigate('/my/new', { replace: true });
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
          <Typography.Title level={2} style={{ marginBottom: 4 }}>Create account</Typography.Title>
          <Typography.Paragraph type="secondary">Register to request services and track your visit live.</Typography.Paragraph>
          {error && <Alert type="error" showIcon message={error} style={{ marginBottom: 16 }} />}
          <Form layout="vertical" onFinish={onFinish} requiredMark={false} size="large">
            <Form.Item name="fullName" label="Full name" rules={[{ required: true, max: 120 }]}>
              <Input autoComplete="name" />
            </Form.Item>
            <Form.Item name="email" label="Email" rules={[{ required: true, type: 'email' }]}>
              <Input autoComplete="email" />
            </Form.Item>
            <Form.Item name="phone" label="Mobile number (optional)"
              rules={[{ pattern: /^[+0-9][0-9 -]{6,19}$/, message: 'Enter a valid phone number' }]}>
              <Input autoComplete="tel" />
            </Form.Item>
            <Form.Item name="password" label="Password" rules={[{ required: true, min: 8, message: 'At least 8 characters' }]} hasFeedback>
              <Input.Password autoComplete="new-password" />
            </Form.Item>
            <Form.Item name="confirm" label="Confirm password" dependencies={['password']} hasFeedback
              rules={[{ required: true }, ({ getFieldValue }) => ({
                validator: (_, v) => (!v || getFieldValue('password') === v ? Promise.resolve() : Promise.reject(new Error('Passwords do not match'))),
              })]}>
              <Input.Password autoComplete="new-password" />
            </Form.Item>
            <Button type="primary" htmlType="submit" block loading={loading}>Create account</Button>
          </Form>
          <Typography.Paragraph style={{ marginTop: 16 }}>
            Already registered? <Link to="/login">Sign in</Link>
          </Typography.Paragraph>
        </div>
      </div>
    </div>
  );
}
