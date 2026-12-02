import {
  CheckOutlined, NotificationOutlined, PauseCircleOutlined, PlayCircleOutlined, PoweroffOutlined,
  SendOutlined, StepForwardOutlined, SwapOutlined, UserDeleteOutlined, FastForwardOutlined, BranchesOutlined,
} from '@ant-design/icons';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import {
  Alert, App, Button, Card, Checkbox, Col, Descriptions, Empty, Form, Input, Modal, Result, Row, Select, Skeleton,
  Space, Statistic, Table, Tabs, Tag, Tooltip, Typography,
} from 'antd';
import { useEffect, useMemo, useState } from 'react';
import { masterApi, queueApi } from '../../api/api';
import { errorMessage } from '../../api/client';
import type { CounterConsole, QueueTicket } from '../../api/types';
import { useAuth } from '../../auth/AuthContext';
import { CounterStatusTag, fmtTime, PageHeader, PriorityTag, StageTag } from '../../components/common';
import { JourneyFlow } from '../../components/JourneyTracker';

type Dialog = null | 'complete' | 'transfer' | 'refer' | 'skip';

function QueueTable({ tickets, onCall, canCall, showCounter }: {
  tickets: QueueTicket[]; onCall: (t: QueueTicket) => void; canCall: boolean; showCounter?: boolean;
}) {
  return (
    <Table<QueueTicket>
      rowKey="stageId" size="small" dataSource={tickets} pagination={{ pageSize: 10, hideOnSinglePage: true }}
      scroll={{ x: 640 }} locale={{ emptyText: <Empty image={Empty.PRESENTED_IMAGE_SIMPLE} description="Nobody waiting" /> }}
      columns={[
        { title: '#', dataIndex: 'position', width: 46 },
        { title: 'Token', dataIndex: 'tokenNumber', render: (t, r) => <Space size={4}><b>{t}</b>{r.priority !== 'NORMAL' && <PriorityTag priority={r.priority} />}</Space> },
        { title: 'Customer', dataIndex: 'customerName' },
        { title: 'Service', dataIndex: 'serviceName', ellipsis: true },
        ...(showCounter ? [{ title: 'Counter', dataIndex: 'counterName', render: (c?: string) => c ?? <Tag>Pool</Tag> }] : []),
        {
          title: 'Waiting', dataIndex: 'waitingMinutes', width: 100,
          render: (m: number, r: QueueTicket) => <Typography.Text type={r.slaBreached ? 'danger' : undefined}>{m} min{r.slaBreached ? ' ⚠' : ''}</Typography.Text>,
        },
        {
          title: '', width: 90, render: (_, r) => r.busyElsewhere
            ? <Tooltip title="Customer is at another counter right now"><Tag color="orange">Busy</Tag></Tooltip>
            : <Button size="small" disabled={!canCall} onClick={() => onCall(r)}>Call</Button>,
        },
      ]}
    />
  );
}

export default function CounterConsolePage() {
  const { user } = useAuth();
  const qc = useQueryClient();
  const { message } = App.useApp();
  const [counterId, setCounterId] = useState<number | undefined>();
  const [dialog, setDialog] = useState<Dialog>(null);
  const [form] = Form.useForm();

  const isAdmin = user?.role === 'ADMIN';
  const { data: counters } = useQuery({
    queryKey: ['live', 'counters', user?.departmentId],
    queryFn: () => masterApi.counters(isAdmin ? undefined : user?.departmentId),
  });
  const { data: operating, isFetched: operatingFetched } = useQuery({ queryKey: ['live', 'operating'], queryFn: queueApi.operating });

  useEffect(() => {
    if (counterId === undefined && operatingFetched) {
      if (operating) setCounterId(operating.id);
      else if (counters?.length) setCounterId(counters.find((c) => c.status === 'CLOSED' && c.active)?.id ?? counters[0].id);
    }
  }, [operating, operatingFetched, counters, counterId]);

  const consoleKey = ['live', 'console', counterId];
  const { data: con, isLoading, isError, error } = useQuery({
    queryKey: consoleKey, queryFn: () => queueApi.console(counterId!), enabled: !!counterId, refetchInterval: 30000,
  });
  const { data: deptServices } = useQuery({ queryKey: ['services', 'active'], queryFn: () => masterApi.services(undefined, true) });

  const run = useMutation({
    mutationFn: async (fn: () => Promise<unknown>) => fn(),
    onSuccess: (res) => {
      if (res && typeof res === 'object' && 'counter' in res) qc.setQueryData(consoleKey, res as CounterConsole);
      void qc.invalidateQueries({ queryKey: ['live'] });
    },
    onError: (e) => message.warning(errorMessage(e)),
  });
  const act = (fn: () => Promise<unknown>, ok?: string) =>
    run.mutate(fn, { onSuccess: () => { if (ok) message.success(ok); setDialog(null); form.resetFields(); } });

  const mineOperating = con && con.counter.operatorId === user?.id;
  const operable = con && (mineOperating || isAdmin);
  const isOpen = con?.counter.status === 'OPEN';
  const isClosed = con?.counter.status === 'CLOSED';
  const current = con?.current;
  const transferTargets = useMemo(
    () => (counters ?? []).filter((c) => con && c.departmentId === con.counter.departmentId && c.id !== con.counter.id && c.status === 'OPEN'),
    [counters, con],
  );

  const counterOptions = (counters ?? []).filter((c) => c.active).map((c) => ({
    value: c.id,
    label: `${isAdmin ? c.departmentCode + ' · ' : ''}${c.name} — ${c.status.toLowerCase()}${c.operatorName ? ` (${c.operatorName})` : ''}`,
  }));

  return (
    <>
      <PageHeader
        title="Counter console"
        subtitle={user?.role === 'STAFF' ? user.departmentName : 'Operate any counter as administrator'}
        extra={<Select style={{ width: 340 }} placeholder="Select counter" value={counterId} onChange={setCounterId}
          options={counterOptions} showSearch optionFilterProp="label" />}
      />
      {!counterId ? <Empty description="No counters available for your department" /> : isLoading ? <Skeleton active /> : isError ? (
        <Result status="error" title="Cannot load counter" subTitle={errorMessage(error)} />
      ) : con && (
        <Space direction="vertical" size="large" style={{ width: '100%' }}>
          <Card>
            <Row gutter={[16, 16]} align="middle">
              <Col flex="auto">
                <Space size="middle" wrap>
                  <Typography.Title level={4} style={{ margin: 0 }}>{con.counter.name}</Typography.Title>
                  <CounterStatusTag status={con.counter.status} />
                  {con.counter.operatorName && <Tag>Operator: {con.counter.operatorName}</Tag>}
                  <Typography.Text type="secondary">
                    Serves: {con.counter.services.length ? con.counter.services.map((s) => s.name).join(', ') : 'all department services'}
                  </Typography.Text>
                </Space>
              </Col>
              <Col><Statistic className="kpi" title="Served today" value={con.stats.servedToday} /></Col>
              <Col><Statistic className="kpi" title="Avg service" value={con.stats.avgServiceMinutesToday} suffix="min" /></Col>
              <Col><Statistic className="kpi" title="My queue" value={con.assignedQueue.length} /></Col>
              <Col>
                <Space wrap>
                  {con.counter.status === 'CLOSED' || !operable ? (
                    <Button type="primary" icon={<PoweroffOutlined />} disabled={!isClosed}
                      onClick={() => act(() => queueApi.open(con.counter.id), 'Counter opened')}>Open counter</Button>
                  ) : (
                    <>
                      {isOpen
                        ? <Button icon={<PauseCircleOutlined />} disabled={!!current} onClick={() => act(() => queueApi.pause(con.counter.id), 'On break — your queue was redistributed')}>Pause</Button>
                        : <Button icon={<PlayCircleOutlined />} onClick={() => act(() => queueApi.resume(con.counter.id), 'Resumed')}>Resume</Button>}
                      <Button danger icon={<PoweroffOutlined />} disabled={!!current}
                        onClick={() => Modal.confirm({
                          title: 'Close this counter?', content: 'Waiting customers will be moved to other open counters.',
                          okText: 'Close counter', okButtonProps: { danger: true },
                          onOk: () => act(() => queueApi.close(con.counter.id), 'Counter closed'),
                        })}>Close</Button>
                    </>
                  )}
                </Space>
              </Col>
            </Row>
          </Card>

          {con.counter.status !== 'CLOSED' && !operable && (
            <Alert type="info" showIcon message={`This counter is operated by ${con.counter.operatorName}. You can view its queue.`} />
          )}

          <Row gutter={[16, 16]}>
            <Col xs={24} xl={10}>
              <Card title="Now serving" style={{ height: '100%' }}>
                {!current ? (
                  <div className="now-serving">
                    <Typography.Paragraph type="secondary">
                      {isOpen ? 'No customer at the counter.' : con.counter.status === 'PAUSED' ? 'Counter is paused.' : 'Open the counter to start serving.'}
                    </Typography.Paragraph>
                    <Button type="primary" size="large" icon={<StepForwardOutlined />} disabled={!isOpen || !operable}
                      loading={run.isPending} onClick={() => act(() => queueApi.callNext(con.counter.id))}>
                      Call next customer
                    </Button>
                  </div>
                ) : (
                  <Space direction="vertical" style={{ width: '100%' }} size="middle">
                    <div className="now-serving">
                      <div className="token">{current.tokenNumber}</div>
                      <Space><StageTag status={current.status} /><PriorityTag priority={current.priority} /></Space>
                    </div>
                    <Descriptions size="small" column={1} bordered>
                      <Descriptions.Item label="Customer">{current.customerName} {current.customerPhone && <Typography.Text type="secondary">· {current.customerPhone}</Typography.Text>}</Descriptions.Item>
                      <Descriptions.Item label="Service">{current.serviceName}</Descriptions.Item>
                      <Descriptions.Item label="Reference">{current.referenceNo}</Descriptions.Item>
                      <Descriptions.Item label="Waited">{current.waitingMinutes} min (queued {fmtTime(current.queuedAt)})</Descriptions.Item>
                    </Descriptions>
                    <Space wrap>
                      {current.status === 'CALLED' && <>
                        <Button type="primary" icon={<PlayCircleOutlined />} onClick={() => act(() => queueApi.start(current.stageId))}>Start service</Button>
                        <Button icon={<NotificationOutlined />} onClick={() => act(() => queueApi.recall(current.stageId), 'Customer recalled')}>Recall</Button>
                        <Button danger icon={<UserDeleteOutlined />} onClick={() => act(() => queueApi.noShow(current.stageId), 'Marked as missed')}>No-show</Button>
                      </>}
                      <Button type={current.status === 'IN_SERVICE' ? 'primary' : 'default'} icon={<CheckOutlined />} onClick={() => setDialog('complete')}>Complete</Button>
                      <Button icon={<BranchesOutlined />} onClick={() => setDialog('refer')}>Refer</Button>
                      <Button icon={<SwapOutlined />} disabled={!transferTargets.length} onClick={() => setDialog('transfer')}>Transfer</Button>
                      <Button icon={<FastForwardOutlined />} onClick={() => setDialog('skip')}>Skip</Button>
                    </Space>
                  </Space>
                )}
              </Card>
            </Col>
            <Col xs={24} xl={14}>
              <Card>
                <Tabs items={[
                  {
                    key: 'mine', label: `Assigned to this counter (${con.assignedQueue.length})`,
                    children: <QueueTable tickets={con.assignedQueue} canCall={!!isOpen && !!operable && !current}
                      onCall={(t) => act(() => queueApi.callSpecific(con.counter.id, t.stageId))} />,
                  },
                  {
                    key: 'dept', label: `Whole department (${con.departmentQueue.length})`,
                    children: <QueueTable tickets={con.departmentQueue} showCounter canCall={!!isOpen && !!operable && !current}
                      onCall={(t) => act(() => queueApi.callSpecific(con.counter.id, t.stageId))} />,
                  },
                ]} />
              </Card>
            </Col>
          </Row>

          {con.currentJourney && (
            <Card title={<Space><span>Customer journey</span><Typography.Text type="secondary">{con.currentJourney.workflowName} · {con.currentJourney.referenceNo}</Typography.Text></Space>}>
              {con.currentJourney.notes && <Alert type="info" message={`Customer note: ${con.currentJourney.notes}`} style={{ marginBottom: 12 }} />}
              <JourneyFlow journey={con.currentJourney} />
            </Card>
          )}
        </Space>
      )}

      {current && (
        <Modal
          open={dialog !== null} forceRender onCancel={() => { setDialog(null); form.resetFields(); }} confirmLoading={run.isPending}
          title={{ complete: 'Complete service', transfer: 'Transfer to another counter', refer: 'Refer to another service', skip: 'Skip this stage' }[dialog ?? 'complete']}
          okText={{ complete: 'Complete', transfer: 'Transfer', refer: 'Add referral', skip: 'Skip stage' }[dialog ?? 'complete']}
          onOk={() => form.validateFields().then((v) => {
            if (dialog === 'complete') act(() => queueApi.complete(current.stageId, v.notes), `${current.tokenNumber} completed — next steps activated`);
            if (dialog === 'transfer') act(() => queueApi.transfer(current.stageId, v.counterId, v.reason), 'Transferred');
            if (dialog === 'refer') act(() => queueApi.refer(current.stageId, v.serviceId, v.notes, v.blocksDownstream ?? true), 'Referral added to the journey');
            if (dialog === 'skip') act(() => queueApi.skip(current.stageId, v.reason), 'Stage skipped');
          })}
        >
          <Form form={form} layout="vertical" initialValues={{ blocksDownstream: true }}>
            {dialog === 'complete' && <Form.Item name="notes" label="Service notes (optional)"><Input.TextArea rows={3} maxLength={1000} /></Form.Item>}
            {dialog === 'transfer' && <>
              <Form.Item name="counterId" label="Target counter" rules={[{ required: true }]}>
                <Select options={transferTargets.map((c) => ({ value: c.id, label: c.name }))} />
              </Form.Item>
              <Form.Item name="reason" label="Reason"><Input maxLength={300} /></Form.Item>
              <Typography.Text type="secondary">The customer keeps their original place in line.</Typography.Text>
            </>}
            {dialog === 'refer' && <>
              <Form.Item name="serviceId" label="Service" rules={[{ required: true }]}>
                <Select showSearch optionFilterProp="label"
                  options={(deptServices ?? []).map((s) => ({ value: s.id, label: `${s.name} — ${s.departmentName}` }))} />
              </Form.Item>
              <Form.Item name="notes" label="Notes for the next department"><Input.TextArea rows={2} maxLength={500} /></Form.Item>
              <Form.Item name="blocksDownstream" valuePropName="checked">
                <Checkbox>Later steps (e.g. billing) wait for this referral</Checkbox>
              </Form.Item>
              <Typography.Text type="secondary"><SendOutlined /> The referral opens as soon as you complete the current service.</Typography.Text>
            </>}
            {dialog === 'skip' && <Form.Item name="reason" label="Reason" rules={[{ required: true, message: 'Please give a reason' }]}><Input maxLength={300} /></Form.Item>}
          </Form>
        </Modal>
      )}
    </>
  );
}
