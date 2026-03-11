import { GraphQLClient } from 'graphql-request';
import { createClient } from 'graphql-ws';

const API_URL = import.meta.env.VITE_API_URL || 'http://localhost:8080/graphql';
const WS_URL = import.meta.env.VITE_WS_URL || 'ws://localhost:8080/graphql/websocket';

const TOKEN_KEY = 'flashdeal_token';

export function getToken(): string | null {
  return localStorage.getItem(TOKEN_KEY);
}

export function setToken(token: string): void {
  localStorage.setItem(TOKEN_KEY, token);
}

export function removeToken(): void {
  localStorage.removeItem(TOKEN_KEY);
}

export const gqlClient = new GraphQLClient(API_URL, {
  headers: () => {
    const token = getToken();
    return token ? { Authorization: `Bearer ${token}` } : {};
  },
});

export const wsClient = createClient({
  url: WS_URL,
  connectionParams: () => {
    const token = getToken();
    return token ? { Authorization: `Bearer ${token}` } : {};
  },
});
