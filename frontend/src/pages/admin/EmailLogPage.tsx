import { EyeOutlined, MailOutlined, RedoOutlined, SendOutlined } from '@ant-design/icons';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Alert, App, Button, Card, Input, Modal, Select, Space, Table, Tag, Tooltip, Typography } from 'antd';
import { useState } from 'react';
import { emailApi } from '../../api/api';
import { errorMessage } from '../../api/client';
import type { EmailLogItem, EmailStatus } from '../../api/types';
import { fmtDateTime, PageHeader } from '../../components/common';

const STATUS_COLOR: Record<EmailStatus, string> = {
  PENDING: 'blue', SENDING: 'processing', SENT: 'green', FAILED: 'red', SKIPPED: 'default',
};

export default function EmailLogPage() {
  const qc = useQueryClient();
  const { message } = App.useApp();
  const [status, setStatus] = useState<EmailStatus | undefined>();
  const [q, setQ] = useState('');
  const [page, setPage] = useState(0);
  const [preview, setPreview] = useState<{ subject: string; html: string } | null>(null);
  const [testTo, setTestTo] = useState('');
  const [testOpen, setTestOpen] = useState(false);

  const { data, isFetching } = useQuery({
    queryKey: ['emails', status, q, page],
    queryFn: () => emailApi.search({ status, q: q || undefined, page, size: 25 }),
    refetchInterval: 10000,
  });
  const refresh = () => qc.invalidateQueries({ queryKey: ['emails'] });

  const resend = useMutation({
    mutationFn: emailApi.resend,
    onSuccess: () => { message.success('Queued for sending'); void refresh(); },
    onError: (e) => message.error(errorMessage(e)),
  });
  const test = useMutation({
    mutationFn: () => emailApi.test(testTo),
    onSuccess: () => { message.success(`Test email queued for ${testTo}`); setTestOpen(false); void refresh(); },
    onError: (e) => message.error(errorMessage(e)),
  });
  const report = useMutation({
    mutationFn: emailApi.dailyReport,
    onSuccess: (r) => { message.success(`Daily report queued for ${r.recipients} administrator(s)`); void refresh(); },
    onError: (e) => message.error(errorMessage(e)),
  });

  const openPreview = async (m: EmailLogItem) => {
    try {
      setPreview({ subject: m.subject, html: await emailApi.body(m.id) });
    } catch (e) {
      message.error(errorMessage(e));
    }
  };

  return (
    <>
      <PageHeader title="Email log" subtitle="Every email QueueFlow sends, with delivery status. Failed emails retry automatically."
        extra={<>
          <Button icon={<SendOutlined />} onClick={() => setTestOpen(true)}>Send test email</Button>
          <Button icon={<MailOutlined />} loading={report.isPending} onClick={() => report.mutate()}>Send today's report now</Button>
        </>} />
      <Alert type="info" showIcon style={{ marginBottom: 16 }}
        message={<>In local development, emails are delivered to Mailpit. Open the inbox at{' '}
          <a href="http://localhost:8026" target="_blank" rel="noreferrer">http://localhost:8026</a>.</>} />
      <Card>
        <Space wrap style={{ marginBottom: 16 }}>
          <Select allowClear placeholder="All statuses" style={{ width: 160 }} value={status}
            onChange={(v) => { setStatus(v); setPage(0); }}
            options={(['SENT', 'PENDING', 'SENDING', 'FAILED', 'SKIPPED'] as EmailStatus[]).map((s) => ({ value: s, label: s }))} />
          <Input.Search placeholder="Recipient, subject or category" allowClear onSearch={(v) => { setQ(v); setPage(0); }} style={{ width: 300 }} />
        </Space>
        <Table<EmailLogItem>
          rowKey="id" size="small" loading={isFetching} dataSource={data?.content} scroll={{ x: 1000 }}
          pagination={{ current: page + 1, pageSize: 25, total: data?.totalElements, showSizeChanger: false, onChange: (p) => setPage(p - 1) }}
          columns={[
            { title: 'Queued', dataIndex: 'createdAt', width: 170, render: fmtDateTime },
            { title: 'To', dataIndex: 'recipient', render: (r, m) => <>{m.recipientName && <div>{m.recipientName}</div>}<Typography.Text type="secondary">{r}</Typography.Text></> },
            { title: 'Category', dataIndex: 'category', width: 110, render: (c) => <Tag>{c}</Tag> },
            { title: 'Subject', dataIndex: 'subject', ellipsis: true },
            {
              title: 'Status', dataIndex: 'status', width: 150,
              render: (s: EmailStatus, m) => (
                <Tooltip title={m.lastError}>
                  <Tag color={STATUS_COLOR[s]}>{s}</Tag>
                  {m.attempts > 1 && <Typography.Text type="secondary">×{m.attempts}</Typography.Text>}
                </Tooltip>
              ),
            },
            { title: 'Sent', dataIndex: 'sentAt', width: 170, render: fmtDateTime },
            {
              title: '', width: 90, render: (_, m) => (
                <Space>
                  <Button type="text" icon={<EyeOutlined />} aria-label="Preview" onClick={() => openPreview(m)} />
                  {(m.status === 'FAILED' || m.status === 'SKIPPED' || m.status === 'SENT') && (
                    <Tooltip title="Send again"><Button type="text" icon={<RedoOutlined />} aria-label="Resend" onClick={() => resend.mutate(m.id)} /></Tooltip>
                  )}
                </Space>
              ),
            },
          ]}
        />
      </Card>
      <Modal open={!!preview} title={preview?.subject} footer={null} onCancel={() => setPreview(null)} width={720}>
        {/* sandboxed: the preview cannot run scripts or reach the app */}
        <iframe title="Email preview" sandbox="" srcDoc={preview?.html} style={{ width: '100%', height: 560, border: '1px solid #eee', borderRadius: 8 }} />
      </Modal>
      <Modal open={testOpen} title="Send a test email" okText="Send" onOk={() => test.mutate()} confirmLoading={test.isPending}
        okButtonProps={{ disabled: !/^\S+@\S+\.\S+$/.test(testTo) }} onCancel={() => setTestOpen(false)}>
        <Input placeholder="recipient@example.com" value={testTo} onChange={(e) => setTestTo(e.target.value)} />
      </Modal>
    </>
  );
}
