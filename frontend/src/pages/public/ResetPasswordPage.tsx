import { Alert, Button, Form, Input, Result, Typography } from 'antd';
import { useState } from 'react';
import { Link, useSearchParams } from 'react-router-dom';
import { authApi } from '../../api/api';
import { errorMessage } from '../../api/client';
import { AuthHero } from './LoginPage';

export default function ResetPasswordPage() {
  const [params] = useSearchParams();
  const token = params.get('token') ?? '';
  const [done, setDone] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(false);

  const onFinish = async ({ password }: { password: string }) => {
    setLoading(true);
    setError(null);
    try {
      await authApi.resetPassword(token, password);
      setDone(true);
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
          {!token ? (
            <Result status="warning" title="Invalid link" subTitle="This reset link is incomplete. Request a new one."
              extra={<Link to="/forgot-password"><Button type="primary">Request a new link</Button></Link>} />
          ) : done ? (
            <Result status="success" title="Password updated" subTitle="You can now sign in with your new password."
              extra={<Link to="/login"><Button type="primary">Sign in</Button></Link>} />
          ) : (
            <>
              <Typography.Title level={2} style={{ marginBottom: 4 }}>Choose a new password</Typography.Title>
              <Typography.Paragraph type="secondary">Use at least 8 characters.</Typography.Paragraph>
              {error && (
                <Alert type="error" showIcon message={error} style={{ marginBottom: 16 }}
                  action={<Link to="/forgot-password">New link</Link>} />
              )}
              <Form layout="vertical" onFinish={onFinish} requiredMark={false} size="large">
                <Form.Item name="password" label="New password" rules={[{ required: true, min: 8, message: 'At least 8 characters' }]} hasFeedback>
                  <Input.Password autoComplete="new-password" />
                </Form.Item>
                <Form.Item name="confirm" label="Confirm new password" dependencies={['password']} hasFeedback
                  rules={[{ required: true }, ({ getFieldValue }) => ({
                    validator: (_, v) => (!v || getFieldValue('password') === v ? Promise.resolve() : Promise.reject(new Error('Passwords do not match'))),
                  })]}>
                  <Input.Password autoComplete="new-password" />
                </Form.Item>
                <Button type="primary" htmlType="submit" block loading={loading}>Update password</Button>
              </Form>
            </>
          )}
        </div>
      </div>
    </div>
  );
}
