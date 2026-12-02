import { DownloadOutlined } from '@ant-design/icons';
import { useQuery } from '@tanstack/react-query';
import { App, Button, Card, Col, DatePicker, Empty, Row, Skeleton, Statistic, Table, Tabs } from 'antd';
import dayjs, { type Dayjs } from 'dayjs';
import { useState } from 'react';
import {
  Bar, BarChart, CartesianGrid, ComposedChart, Legend, Line, Pie, PieChart, ResponsiveContainer, Tooltip, XAxis, YAxis, Cell,
} from 'recharts';
import { platformApi } from '../../api/api';
import { errorMessage } from '../../api/client';
import { downloadBlob, fmtMinutes, PageHeader } from '../../components/common';

const COLORS = ['#1554d1', '#13c2c2', '#faad14', '#eb2f96', '#722ed1', '#52c41a', '#fa541c'];

export default function ReportsPage() {
  const { message } = App.useApp();
  const [range, setRange] = useState<[Dayjs, Dayjs]>([dayjs().subtract(7, 'day'), dayjs()]);
  const from = range[0].format('YYYY-MM-DD');
  const to = range[1].format('YYYY-MM-DD');
  const { data: r, isLoading } = useQuery({ queryKey: ['report', from, to], queryFn: () => platformApi.report(from, to) });

  const exportCsv = async () => {
    try {
      downloadBlob(await platformApi.exportCsv(from, to), `queueflow-${from}_${to}.csv`);
    } catch (e) {
      message.error(errorMessage(e));
    }
  };

  const s = r?.summary;
  return (
    <>
      <PageHeader title="Analytics & reports" subtitle="Service performance over a date range"
        extra={<>
          <DatePicker.RangePicker value={range} allowClear={false} disabledDate={(d) => d.isAfter(dayjs())}
            onChange={(v) => v?.[0] && v[1] && setRange([v[0], v[1]])}
            presets={[
              { label: 'Today', value: [dayjs(), dayjs()] },
              { label: 'Last 7 days', value: [dayjs().subtract(7, 'day'), dayjs()] },
              { label: 'Last 30 days', value: [dayjs().subtract(30, 'day'), dayjs()] },
            ]} />
          <Button icon={<DownloadOutlined />} onClick={exportCsv}>Export CSV</Button>
        </>} />
      {isLoading || !s || !r ? <Skeleton active /> : (
        <>
          <Row gutter={[16, 16]}>
            {[
              ['Journeys', s.totalJourneys, ''],
              ['Completion rate', s.completionRate, '%'],
              ['Services delivered', s.stagesServed, ''],
              ['Avg wait', s.avgWaitMinutes, 'min'],
              ['Avg service', s.avgServiceMinutes, 'min'],
              ['Avg journey', s.avgJourneyMinutes, 'min'],
              ['Waits over SLA', s.slaBreachRate, '%'],
              ['No-shows', s.noShows, ''],
            ].map(([t, v, suf]) => (
              <Col xs={12} md={6} xxl={3} key={t as string}><Card><Statistic title={t} value={v as number} suffix={suf} /></Card></Col>
            ))}
          </Row>
          <Row gutter={[16, 16]} style={{ marginTop: 16 }}>
            <Col xs={24} xl={16}>
              <Card title="Daily volume and average wait">
                <ResponsiveContainer width="100%" height={300}>
                  <ComposedChart data={r.daily.map((d) => ({ ...d, label: dayjs(d.date).format('DD MMM') }))}>
                    <CartesianGrid strokeDasharray="3 3" vertical={false} />
                    <XAxis dataKey="label" />
                    <YAxis yAxisId="l" allowDecimals={false} />
                    <YAxis yAxisId="r" orientation="right" unit=" min" />
                    <Tooltip />
                    <Legend />
                    <Bar yAxisId="l" dataKey="journeys" name="Journeys" fill="#91caff" />
                    <Bar yAxisId="l" dataKey="completed" name="Completed" fill="#1554d1" />
                    <Line yAxisId="r" dataKey="avgWaitMinutes" name="Avg wait (min)" stroke="#fa541c" strokeWidth={2} />
                  </ComposedChart>
                </ResponsiveContainer>
              </Card>
            </Col>
            <Col xs={24} xl={8}>
              <Card title="Channel mix">
                <ResponsiveContainer width="100%" height={300}>
                  <PieChart>
                    <Pie dataKey="value" nameKey="name" innerRadius={60} outerRadius={100} label
                      data={[{ name: 'Walk-in', value: s.walkIns }, { name: 'Online', value: s.online }]}>
                      <Cell fill="#1554d1" /><Cell fill="#13c2c2" />
                    </Pie>
                    <Tooltip /><Legend />
                  </PieChart>
                </ResponsiveContainer>
              </Card>
            </Col>
          </Row>
          <Row gutter={[16, 16]} style={{ marginTop: 16 }}>
            <Col xs={24} xl={12}>
              <Card title="Arrivals by hour of day">
                <ResponsiveContainer width="100%" height={280}>
                  <BarChart data={r.hourly.filter((h) => h.hour >= 7 && h.hour <= 20)}>
                    <CartesianGrid strokeDasharray="3 3" vertical={false} />
                    <XAxis dataKey="hour" tickFormatter={(h) => `${h}h`} />
                    <YAxis allowDecimals={false} />
                    <Tooltip labelFormatter={(h) => `${h}:00 – ${h}:59`} /><Legend />
                    <Bar dataKey="arrivals" name="Arrivals" fill="#1554d1" />
                    <Bar dataKey="served" name="Services completed" fill="#52c41a" />
                  </BarChart>
                </ResponsiveContainer>
              </Card>
            </Col>
            <Col xs={24} xl={12}>
              <Card title="Average wait vs. service time by department">
                <ResponsiveContainer width="100%" height={280}>
                  <BarChart data={r.departments}>
                    <CartesianGrid strokeDasharray="3 3" vertical={false} />
                    <XAxis dataKey="code" />
                    <YAxis unit=" m" />
                    <Tooltip /><Legend />
                    <Bar dataKey="avgWaitMinutes" name="Avg wait" fill="#faad14" />
                    <Bar dataKey="avgServiceMinutes" name="Avg service" fill="#1554d1" />
                  </BarChart>
                </ResponsiveContainer>
              </Card>
            </Col>
          </Row>
          <Card style={{ marginTop: 16 }}>
            <Tabs items={[
              {
                key: 'd', label: 'Departments', children: (
                  <Table rowKey="departmentId" dataSource={r.departments} pagination={false} scroll={{ x: 800 }} columns={[
                    { title: 'Department', dataIndex: 'name' }, { title: 'Served', dataIndex: 'served' },
                    { title: 'Avg wait', dataIndex: 'avgWaitMinutes', render: fmtMinutes },
                    { title: 'Max wait', dataIndex: 'maxWaitMinutes', render: fmtMinutes },
                    { title: 'Avg service', dataIndex: 'avgServiceMinutes', render: fmtMinutes },
                    { title: 'Over SLA', dataIndex: 'slaBreachRate', render: (v) => `${v}%` },
                    { title: 'No-shows', dataIndex: 'noShows' }, { title: 'Skipped', dataIndex: 'skipped' },
                  ]} />
                ),
              },
              {
                key: 'c', label: 'Counters', children: (
                  <Table rowKey="counterId" dataSource={r.counters} pagination={false} scroll={{ x: 700 }} columns={[
                    { title: 'Counter', dataIndex: 'counterName' }, { title: 'Department', dataIndex: 'departmentName' },
                    { title: 'Served', dataIndex: 'served' }, { title: 'Avg service', dataIndex: 'avgServiceMinutes', render: fmtMinutes },
                    { title: 'Busy time', dataIndex: 'busyMinutes', render: fmtMinutes },
                  ]} />
                ),
              },
              {
                key: 's', label: 'Staff', children: (
                  <Table rowKey="userId" dataSource={r.staff} pagination={false} columns={[
                    { title: 'Staff', dataIndex: 'name' }, { title: 'Department', dataIndex: 'departmentName' },
                    { title: 'Served', dataIndex: 'served' }, { title: 'Avg service', dataIndex: 'avgServiceMinutes', render: fmtMinutes },
                  ]} />
                ),
              },
              {
                key: 'w', label: 'Workflows', children: r.workflows.length ? (
                  <Row gutter={16}>
                    <Col xs={24} lg={14}>
                      <Table rowKey="workflowName" dataSource={r.workflows} pagination={false} columns={[
                        { title: 'Workflow', dataIndex: 'workflowName' }, { title: 'Journeys', dataIndex: 'journeys' },
                        { title: 'Completed', dataIndex: 'completed' },
                        { title: 'Avg duration', dataIndex: 'avgJourneyMinutes', render: fmtMinutes },
                      ]} />
                    </Col>
                    <Col xs={24} lg={10}>
                      <ResponsiveContainer width="100%" height={280}>
                        <PieChart>
                          <Pie data={r.workflows} dataKey="journeys" nameKey="workflowName" outerRadius={100}>
                            {r.workflows.map((_, i) => <Cell key={i} fill={COLORS[i % COLORS.length]} />)}
                          </Pie>
                          <Tooltip />
                        </PieChart>
                      </ResponsiveContainer>
                    </Col>
                  </Row>
                ) : <Empty />,
              },
            ]} />
          </Card>
        </>
      )}
    </>
  );
}
