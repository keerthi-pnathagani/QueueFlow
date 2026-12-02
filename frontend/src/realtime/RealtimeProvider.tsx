import { Client } from '@stomp/stompjs';
import { useQueryClient } from '@tanstack/react-query';
import { App } from 'antd';
import { createContext, useContext, useEffect, useRef, useState, type ReactNode } from 'react';
import type { Notification } from '../api/types';

interface RealtimeState {
  connected: boolean;
}

const RealtimeContext = createContext<RealtimeState>({ connected: false });

function wsUrl() {
  const proto = window.location.protocol === 'https:' ? 'wss' : 'ws';
  return `${proto}://${window.location.host}/ws`;
}

/**
 * Connects to the backend STOMP endpoint. Queue changes invalidate cached queries so every open screen
 * refreshes itself; personal notifications pop up as toasts. Pass no token for anonymous (display board) use.
 */
export function RealtimeProvider({ token, children }: { token: string | null; children: ReactNode }) {
  const queryClient = useQueryClient();
  const { notification } = App.useApp();
  const [connected, setConnected] = useState(false);
  const clientRef = useRef<Client | null>(null);

  useEffect(() => {
    const client = new Client({
      brokerURL: wsUrl(),
      connectHeaders: token ? { Authorization: `Bearer ${token}` } : {},
      reconnectDelay: 4000,
      heartbeatIncoming: 10000,
      heartbeatOutgoing: 10000,
      onConnect: () => {
        setConnected(true);
        client.subscribe('/topic/queues', () => {
          // Refresh everything queue-related; React Query refetches only queries currently on screen.
          void queryClient.invalidateQueries({ queryKey: ['live'] });
        });
        if (token) {
          client.subscribe('/user/queue/notifications', (msg) => {
            const n = JSON.parse(msg.body) as Notification;
            const important = n.type === 'CALLED' || n.type === 'RECALLED';
            notification[important ? 'warning' : 'info']({
              message: n.title,
              description: n.message,
              placement: 'bottomRight',
              duration: important ? 0 : 6,
            });
            void queryClient.invalidateQueries({ queryKey: ['notifications'] });
            void queryClient.invalidateQueries({ queryKey: ['live'] });
          });
        }
      },
      onWebSocketClose: () => setConnected(false),
      onStompError: () => setConnected(false),
    });
    client.activate();
    clientRef.current = client;
    return () => {
      void client.deactivate();
      clientRef.current = null;
      setConnected(false);
    };
  }, [token, queryClient, notification]);

  return <RealtimeContext.Provider value={{ connected }}>{children}</RealtimeContext.Provider>;
}

export const useRealtime = () => useContext(RealtimeContext);
