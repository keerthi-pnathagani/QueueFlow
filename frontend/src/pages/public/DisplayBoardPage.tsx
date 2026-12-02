import { useQuery } from '@tanstack/react-query';
import { Empty, Select, Spin } from 'antd';
import dayjs from 'dayjs';
import { useEffect, useState } from 'react';
import { queueApi } from '../../api/api';
import { useRealtime } from '../../realtime/RealtimeProvider';

/** Full-screen lobby display: who is being served where, and who is next. Updates live, no login needed. */
export default function DisplayBoardPage() {
  const [dept, setDept] = useState<number | undefined>(() => {
    const p = new URLSearchParams(window.location.search).get('department');
    return p ? Number(p) : undefined;
  });
  const [now, setNow] = useState(dayjs());
  const { connected } = useRealtime();
  const { data, isLoading } = useQuery({
    queryKey: ['live', 'display', dept],
    queryFn: () => queueApi.display(dept),
    refetchInterval: connected ? 60000 : 10000,
  });
  const { data: all } = useQuery({ queryKey: ['display-all'], queryFn: () => queueApi.display() });

  useEffect(() => {
    const t = setInterval(() => setNow(dayjs()), 1000);
    return () => clearInterval(t);
  }, []);

  return (
    <div className="display">
      <div className="display-head">
        <div>
          <h1>Now Serving</h1>
          <span style={{ color: '#8fb3ff' }}>Please watch for your token number · {connected ? 'live' : 'reconnecting…'}</span>
        </div>
        <div style={{ display: 'flex', gap: 16, alignItems: 'center' }}>
          <Select allowClear placeholder="All departments" style={{ width: 220 }} value={dept}
            onChange={(v) => setDept(v)} options={all?.departments.map((d) => ({ value: d.id, label: d.name }))} />
          <div className="display-clock">{now.format('HH:mm:ss')}</div>
        </div>
      </div>
      {isLoading ? <Spin size="large" /> : !data?.departments.length ? <Empty description="No departments" /> : (
        <div className="display-grid">
          {data.departments.map((d) => (
            <div className="display-card" key={d.id}>
              <h2>{d.name}</h2>
              <div className="loc">{d.location} · {d.waiting} waiting{d.waiting > 0 ? ` · ~${d.estimatedWaitMinutes} min` : ''}</div>
              {d.nowServing.length === 0 && <div className="display-row"><span style={{ opacity: .6 }}>—</span><span style={{ opacity: .6, fontSize: 16 }}>No one at counters</span></div>}
              {d.nowServing.map((s) => (
                <div key={s.tokenNumber} className={`display-row ${s.status === 'CALLED' ? 'called' : ''}`}>
                  <span className="tok">{s.tokenNumber}</span>
                  <span>→ {s.counterName}</span>
                </div>
              ))}
              {d.upNext.length > 0 && (
                <div className="display-next">Next: {d.upNext.map((t) => <b key={t}>{t}</b>)}</div>
              )}
            </div>
          ))}
        </div>
      )}
    </div>
  );
}
