import { useEffect, useRef, useState } from 'react';
import { Client } from '@stomp/stompjs';
import { freshAccessToken } from '../api/client.js';

/**
 * Subscribes to live order events of one outlet over STOMP/WebSocket and calls onEvent for each.
 * Reconnects automatically and refreshes the access token before every connection attempt.
 * Returns the connection state: 'connecting' | 'connected' | 'disconnected'.
 */
export default function useOrderStream(outletId, onEvent) {
  const [state, setState] = useState('disconnected');
  const handler = useRef(onEvent);
  handler.current = onEvent;

  useEffect(() => {
    if (!outletId) {
      setState('disconnected');
      return undefined;
    }
    const scheme = window.location.protocol === 'https:' ? 'wss' : 'ws';
    const client = new Client({
      brokerURL: `${scheme}://${window.location.host}/ws`,
      reconnectDelay: 3000,
      heartbeatIncoming: 10000,
      heartbeatOutgoing: 10000,
      beforeConnect: async () => {
        setState('connecting');
        const token = await freshAccessToken();
        client.connectHeaders = { Authorization: `Bearer ${token}` };
      },
      onConnect: () => {
        setState('connected');
        client.subscribe(`/topic/outlets/${outletId}/orders`, (message) => {
          try {
            handler.current(JSON.parse(message.body));
          } catch {
            // Ignore malformed events; the periodic refresh keeps the board correct.
          }
        });
      },
      onWebSocketClose: () => setState('disconnected'),
      onStompError: () => setState('disconnected'),
    });
    client.activate();
    return () => {
      client.deactivate();
    };
  }, [outletId]);

  return state;
}
