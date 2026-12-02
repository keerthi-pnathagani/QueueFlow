import { MailOutlined } from '@ant-design/icons';
import { Alert, Button, Form, Input, Result, Typography } from 'antd';
import { useState } from 'react';
import { Link } from 'react-router-dom';
import { authApi } from '../../api/api';
import { errorMessage } from '../../api/client';
import { AuthHero } from './LoginPage';

export default function ForgotPasswordPage() {
  const [sentTo, setSentTo] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [loading, setLoading] = useState(false);

  const onFinish = async ({ email }: { email: string }) => {
    setLoading(true);
    setError(null);
    try {
      await authApi.forgotPassword(email);
      setSentTo(email);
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
          {sentTo ? (
            <Result status="success" title="Check your email"
              subTitle={<>If an account exists for <b>{sentTo}</b>, we've sent a link to reset the password. The link expires in 30 minutes.</>}
              extra={<Link to="/login"><Button type="primary">Back to sign in</Button></Link>} />
          ) : (
            <>
              <Typography.Title level={2} style={{ marginBottom: 4 }}>Forgot password</Typography.Title>
              <Typography.Paragraph type="secondary">Enter your account email and we'll send you a reset link.</Typography.Paragraph>
              {error && <Alert type="error" showIcon message={error} style={{ marginBottom: 16 }} />}
              <Form layout="vertical" onFinish={onFinish} requiredMark={false} size="large">
                <Form.Item name="email" label="Email" rules={[{ required: true, type: 'email', message: 'Enter a valid email' }]}>
                  <Input prefix={<MailOutlined />} autoComplete="email" />
                </Form.Item>
                <Button type="primary" htmlType="submit" block loading={loading}>Send reset link</Button>
              </Form>
              <Typography.Paragraph style={{ marginTop: 16 }}><Link to="/login">Back to sign in</Link></Typography.Paragraph>
            </>
          )}
        </div>
      </div>
    </div>
  );
}
