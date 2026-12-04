import http from 'k6/http';
import { check, group, sleep } from 'k6';

const BASE_URL = __ENV.APEX_BASE_URL || 'http://127.0.0.1:8080';
const LOGIN = __ENV.APEX_K6_USER || 'v5_dono';
const PASSWORD = __ENV.APEX_K6_PASSWORD || 'Apex@2026';
const FILIAL_ID = __ENV.APEX_K6_FILIAL_ID || '1';
const COMPETENCIA = __ENV.APEX_K6_COMPETENCIA || '2026-11';

export const options = {
  stages: [
    { duration: '15s', target: 10 },
    { duration: '30s', target: 30 },
    { duration: '15s', target: 0 }
  ],
  thresholds: {
    http_req_duration: ['p(95)<1500'],
    http_req_failed: ['rate<0.01']
  }
};

export function setup() {
  const loginRes = http.post(
    `${BASE_URL}/api/auth/login`,
    JSON.stringify({ login: LOGIN, senha: PASSWORD }),
    { headers: { 'Content-Type': 'application/json' } }
  );
  check(loginRes, { 'setup login status 200': (r) => r.status === 200 });
  const body = loginRes.json();
  return {
    token: body && body.accessToken ? body.accessToken : ''
  };
}

export default function (data) {
  const headers = {
    Authorization: `Bearer ${data.token}`,
    'X-Filial-Id': FILIAL_ID
  };

  group('DRE Gerencial 17 Linhas', () => {
    const res = http.get(
      `${BASE_URL}/api/financeiro/dre?tipoPeriodo=MENSAL&competencia=${COMPETENCIA}`,
      { headers }
    );
    check(res, { 'DRE status 200': (r) => r.status === 200 });
  });

  group('Fluxo de Caixa Painel', () => {
    const res = http.get(`${BASE_URL}/api/financeiro/fluxo-caixa`, { headers });
    check(res, { 'FluxoCaixa status 200': (r) => r.status === 200 });
  });

  group('Indicadores Administrativos', () => {
    const res = http.get(
      `${BASE_URL}/api/financeiro/indicadores?competencia=${COMPETENCIA}`,
      { headers }
    );
    check(res, { 'Indicadores status 200': (r) => r.status === 200 });
  });

  sleep(0.5);
}
