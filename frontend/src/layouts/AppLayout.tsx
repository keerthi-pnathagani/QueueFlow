import {
  ApartmentOutlined, AuditOutlined, BarChartOutlined, BellOutlined, BranchesOutlined, DashboardOutlined,
  DesktopOutlined, HistoryOutlined, MailOutlined, LogoutOutlined, MenuOutlined, PlusCircleOutlined, ProfileOutlined,
  SearchOutlined, ShopOutlined, TeamOutlined, ToolOutlined, UnorderedListOutlined, UserAddOutlined, UserOutlined,
} from '@ant-design/icons';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { Avatar, Badge, Button, Drawer, Dropdown, Empty, Grid, Layout, List, Menu, Popover, Space, Tag, Typography } from 'antd';
import type { MenuProps } from 'antd';
import { useState } from 'react';
import { Outlet, useLocation, useNavigate } from 'react-router-dom';
import { platformApi } from '../api/api';
import { useAuth } from '../auth/AuthContext';
import { fmtAgo } from '../components/common';
import { useRealtime } from '../realtime/RealtimeProvider';

type Item = Required<MenuProps>['items'][number];

function menuFor(role?: string): Item[] {
  const staffOps: Item[] = [
    { key: '/staff/console', icon: <DesktopOutlined />, label: 'Counter Console' },
    { key: '/staff/walk-in', icon: <UserAddOutlined />, label: 'Walk-in Registration' },
    { key: '/staff/queues', icon: <UnorderedListOutlined />, label: 'Department Queues' },
    { key: '/staff/lookup', icon: <SearchOutlined />, label: 'Journey Lookup' },
  ];
  if (role === 'ADMIN') {
    return [
      { key: '/admin', icon: <DashboardOutlined />, label: 'Operations Dashboard' },
      { key: '/admin/reports', icon: <BarChartOutlined />, label: 'Analytics & Reports' },
      { key: '/admin/journeys', icon: <ProfileOutlined />, label: 'All Journeys' },
      { type: 'group', label: 'Operations', children: staffOps },
      {
        type: 'group', label: 'Configuration', children: [
          { key: '/admin/departments', icon: <ApartmentOutlined />, label: 'Departments' },
          { key: '/admin/services', icon: <ShopOutlined />, label: 'Services' },
          { key: '/admin/counters', icon: <ToolOutlined />, label: 'Counters' },
          { key: '/admin/workflows', icon: <BranchesOutlined />, label: 'Service Workflows' },
          { key: '/admin/users', icon: <TeamOutlined />, label: 'Users & Staff' },
          { key: '/admin/emails', icon: <MailOutlined />, label: 'Email Log' },
          { key: '/admin/audit', icon: <AuditOutlined />, label: 'Audit Log' },
        ],
      },
    ];
  }
  if (role === 'STAFF') return staffOps;
  return [
    { key: '/my', icon: <DashboardOutlined />, label: 'My Journey' },
    { key: '/my/new', icon: <PlusCircleOutlined />, label: 'New Service Request' },
    { key: '/my/history', icon: <HistoryOutlined />, label: 'History' },
  ];
}

function NotificationBell() {
  const qc = useQueryClient();
  const { data: count } = useQuery({ queryKey: ['notifications', 'count'], queryFn: platformApi.unreadCount, refetchInterval: 60000 });
  const { data: list, isLoading } = useQuery({ queryKey: ['notifications', 'list'], queryFn: () => platformApi.notifications(20) });
  const readAll = useMutation({
    mutationFn: platformApi.markAllRead,
    onSuccess: () => qc.invalidateQueries({ queryKey: ['notifications'] }),
  });
  const content = (
    <div style={{ width: 360, maxHeight: 440, overflow: 'auto' }}>
      <List
        loading={isLoading}
        locale={{ emptyText: <Empty description="No notifications" image={Empty.PRESENTED_IMAGE_SIMPLE} /> }}
        dataSource={list ?? []}
        renderItem={(n) => (
          <List.Item style={{ background: n.read ? undefined : 'var(--qf-unread)', padding: '8px 10px' }}>
            <List.Item.Meta
              title={<Space><span>{n.title}</span>{!n.read && <Tag color="blue">new</Tag>}</Space>}
              description={<><div>{n.message}</div><Typography.Text type="secondary" style={{ fontSize: 12 }}>{fmtAgo(n.createdAt)}</Typography.Text></>}
            />
          </List.Item>
        )}
      />
    </div>
  );
  return (
    <Popover
      trigger="click"
      placement="bottomRight"
      title={<Space style={{ width: '100%', justifyContent: 'space-between' }}><span>Notifications</span>
        <Button size="small" type="link" onClick={() => readAll.mutate()} disabled={!count?.unread}>Mark all read</Button></Space>}
      content={content}
    >
      <Badge count={count?.unread ?? 0} size="small">
        <Button type="text" shape="circle" icon={<BellOutlined style={{ fontSize: 18 }} />} aria-label="Notifications" />
      </Badge>
    </Popover>
  );
}

export default function AppLayout() {
  const { user, signOut } = useAuth();
  const { connected } = useRealtime();
  const navigate = useNavigate();
  const location = useLocation();
  const screens = Grid.useBreakpoint();
  const [drawer, setDrawer] = useState(false);
  const items = menuFor(user?.role);

  const flatKeys: string[] = [];
  const walk = (list: Item[]) => list.forEach((i) => {
    if (!i) return;
    if ('children' in i && i.children) walk(i.children as Item[]);
    else if (i.key) flatKeys.push(String(i.key));
  });
  walk(items);
  const selected = flatKeys.filter((k) => location.pathname === k || location.pathname.startsWith(k + '/'))
    .sort((a, b) => b.length - a.length)[0];

  const menu = (
    <Menu mode="inline" items={items} selectedKeys={selected ? [selected] : []}
      onClick={(e) => { navigate(e.key); setDrawer(false); }} style={{ borderInlineEnd: 0 }} />
  );
  const brand = (
    <div className="brand" onClick={() => navigate('/')}>
      <img src="/favicon.svg" alt="" width={28} height={28} />
      <span>QueueFlow</span>
    </div>
  );

  return (
    <Layout style={{ minHeight: '100vh' }}>
      {screens.lg ? (
        <Layout.Sider width={250} theme="light" className="app-sider">
          {brand}
          {menu}
        </Layout.Sider>
      ) : (
        <Drawer open={drawer} onClose={() => setDrawer(false)} placement="left" width={260} styles={{ body: { padding: 0 } }} title={brand}>
          {menu}
        </Drawer>
      )}
      <Layout>
        <Layout.Header className="app-header">
          <Space>
            {!screens.lg && <Button type="text" icon={<MenuOutlined />} onClick={() => setDrawer(true)} aria-label="Menu" />}
            <Tag color={connected ? 'green' : 'default'}>{connected ? 'Live' : 'Offline'}</Tag>
            <Button type="link" href="/display" target="_blank" icon={<DesktopOutlined />}>Display board</Button>
          </Space>
          <Space size="middle">
            <NotificationBell />
            <Dropdown
              menu={{
                items: [
                  { key: 'profile', icon: <UserOutlined />, label: 'My profile', onClick: () => navigate('/profile') },
                  { type: 'divider' },
                  { key: 'logout', icon: <LogoutOutlined />, label: 'Sign out', onClick: () => { signOut(); navigate('/login'); } },
                ],
              }}
            >
              <Space style={{ cursor: 'pointer' }}>
                <Avatar style={{ background: '#1554d1' }}>{user?.fullName?.charAt(0)}</Avatar>
                {screens.md && (
                  <span style={{ lineHeight: 1.2, display: 'inline-flex', flexDirection: 'column' }}>
                    <b>{user?.fullName}</b>
                    <Typography.Text type="secondary" style={{ fontSize: 12 }}>
                      {user?.role === 'STAFF' ? `Staff · ${user.departmentName ?? ''}` : user?.role === 'ADMIN' ? 'Administrator' : 'Customer'}
                    </Typography.Text>
                  </span>
                )}
              </Space>
            </Dropdown>
          </Space>
        </Layout.Header>
        <Layout.Content className="app-content">
          <Outlet />
        </Layout.Content>
      </Layout>
    </Layout>
  );
}
