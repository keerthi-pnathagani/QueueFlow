import { useQuery } from '@tanstack/react-query';
import { Card, Col, Progress, Row, Skeleton, Statistic, Table, Tag, Tooltip, Typography } from 'antd';
import dayjs from 'dayjs';
import { Bar, BarChart, CartesianGrid, Legend, ResponsiveContainer, Tooltip as RTooltip, XAxis, YAxis } from 'recharts';
import { platformApi, queueApi } from '../../api/api';
import type { DepartmentLoad } from '../../api/types';
import { fmtMinutes, LOAD_COLORS, PageHeader } from '../../components/common';

export default function AdminDashboard() {
  const today = dayjs().format('YYYY-MM-DD');
  const { data: overview, isLoading } = useQuery({ queryKey: ['live', 'overview'], queryFn: queueApi.overview, refetchInterval: 30000 });
  const { data: report } = useQuery({ queryKey: ['live', 'report-today'], queryFn: () => platformApi.report(today, today), refetchInterval: 60000 });
  const s = report?.summary;
  const totals = (overview ?? []).reduce(
    (a, d) => ({ waiting: a.waiting + d.waiting, serving: a.serving + d.called + d.inService, open: a.open + d.openCounters, counters: a.counters + d.totalCounters, breaches: a.breaches + d.slaBreaches }),
    { waiting: 0, serving: 0, open: 0, counters: 0, breaches: 0 },
  );

  return (
    <>
      <PageHeader title="Operations dashboard" subtitle={`Live status across all departments · ${dayjs().format('dddd, DD MMM YYYY')}`} />
      <Row gutter={[16, 16]}>
        <Col xs={12} md={8} xl={4}><Card><Statistic title="Waiting now" value={totals.waiting} /></Card></Col>
        <Col xs={12} md={8} xl={4}><Card><Statistic title="Being served" value={totals.serving} /></Card></Col>
        <Col xs={12} md={8} xl={4}><Card><Statistic title="Counters open" value={totals.open} suffix={`/ ${totals.counters}`} /></Card></Col>
        <Col xs={12} md={8} xl={4}><Card><Statistic title="Over SLA now" value={totals.breaches} valueStyle={{ color: totals.breaches ? '#cf1322' : undefined }} /></Card></Col>
        <Col xs={12} md={8} xl={4}><Card><Statistic title="Journeys today" value={s?.totalJourneys ?? 0} suffix={<Typography.Text type="secondary" style={{ fontSize: 13 }}>{s?.completedJourneys ?? 0} done</Typography.Text>} /></Card></Col>
        <Col xs={12} md={8} xl={4}><Card><Statistic title="Avg wait today" value={s?.avgWaitMinutes ?? 0} suffix="min" /></Card></Col>
      </Row>

      <Row gutter={[16, 16]} style={{ marginTop: 16 }}>
        <Col xs={24} xl={15}>
          <Card title="Department load">
            {isLoading ? <Skeleton active /> : (
              <Table<DepartmentLoad>
                rowKey="departmentId" size="middle" dataSource={overview} pagination={false} scroll={{ x: 760 }}
                columns={[
                  { title: 'Department', dataIndex: 'name', render: (n, d) => <><b>{n}</b><div><Typography.Text type="secondary" style={{ fontSize: 12 }}>{d.location}</Typography.Text></div></> },
                  { title: 'Load', dataIndex: 'loadLevel', render: (l) => <Tag color={LOAD_COLORS[l]}>{l}</Tag> },
                  { title: 'Waiting', dataIndex: 'waiting' },
                  { title: 'Serving', render: (_, d) => d.called + d.inService },
                  {
                    title: 'Counters', render: (_, d) => (
                      <Tooltip title={`${d.openCounters} open, ${d.pausedCounters} paused, ${d.totalCounters} total`}>
                        <Progress percent={d.totalCounters ? Math.round((d.openCounters / d.totalCounters) * 100) : 0} size="small"
                          format={() => `${d.openCounters}/${d.totalCounters}`} style={{ width: 110 }} />
                      </Tooltip>
                    ),
                  },
                  { title: 'Longest wait', dataIndex: 'longestWaitMinutes', render: (m) => fmtMinutes(m) },
                  { title: 'Clears in', dataIndex: 'estimatedClearMinutes', render: (m, d) => d.waiting && !d.openCounters ? <Tag color="red">no counter</Tag> : fmtMinutes(m) },
                  { title: 'Over SLA', dataIndex: 'slaBreaches', render: (n) => n ? <Tag color="red">{n}</Tag> : 0 },
                ]}
              />
            )}
          </Card>
        </Col>
        <Col xs={24} xl={9}>
          <Card title="Queue vs. capacity">
            <ResponsiveContainer width="100%" height={330}>
              <BarChart data={overview ?? []}>
                <CartesianGrid strokeDasharray="3 3" vertical={false} />
                <XAxis dataKey="code" />
                <YAxis allowDecimals={false} />
                <RTooltip />
                <Legend />
                <Bar dataKey="waiting" name="Waiting" fill="#1554d1" radius={[4, 4, 0, 0]} />
                <Bar dataKey="openCounters" name="Open counters" fill="#52c41a" radius={[4, 4, 0, 0]} />
              </BarChart>
            </ResponsiveContainer>
          </Card>
        </Col>
      </Row>

      {report && (
        <Row gutter={[16, 16]} style={{ marginTop: 16 }}>
          <Col xs={24} xl={14}>
            <Card title="Today by hour">
              <ResponsiveContainer width="100%" height={260}>
                <BarChart data={report.hourly.filter((h) => h.hour >= 7 && h.hour <= 20)}>
                  <CartesianGrid strokeDasharray="3 3" vertical={false} />
                  <XAxis dataKey="hour" tickFormatter={(h) => `${h}:00`} />
                  <YAxis allowDecimals={false} />
                  <RTooltip labelFormatter={(h) => `${h}:00 – ${h}:59`} />
                  <Legend />
                  <Bar dataKey="arrivals" name="New journeys" fill="#1554d1" />
                  <Bar dataKey="served" name="Services completed" fill="#13c2c2" />
                </BarChart>
              </ResponsiveContainer>
            </Card>
          </Col>
          <Col xs={24} xl={10}>
            <Card title="Today's top staff">
              <Table rowKey="userId" size="small" pagination={false} dataSource={report.staff.slice(0, 6)}
                locale={{ emptyText: 'No services completed yet today' }}
                columns={[
                  { title: 'Staff', dataIndex: 'name' },
                  { title: 'Department', dataIndex: 'departmentName' },
                  { title: 'Served', dataIndex: 'served' },
                  { title: 'Avg min', dataIndex: 'avgServiceMinutes' },
                ]} />
            </Card>
          </Col>
        </Row>
      )}
    </>
  );
}
