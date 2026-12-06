import http from 'k6/http';
import { check, group, sleep } from 'k6';

const BASE_URL = __ENV.APEX_BASE_URL || 'http://127.0.0.1:8080';
const LOGIN = __ENV.APEX_K6_USER || 'v5_dono';
const PASSWORD = __ENV.APEX_K6_PASSWORD || 'Apex@2026';
const CONSENT_VERSION = __ENV.APEX_K6_CONSENT_VERSION || '2026-01';
const FILIAL_ID = __ENV.APEX_K6_FILIAL_ID || '1';
const COMPETENCIA = __ENV.APEX_K6_COMPETENCIA || '2026-11';
const LICENSE_KEY = __ENV.APEX_K6_LICENSE_KEY || '';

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
  const loginHeaders = { 'Content-Type': 'application/json' };
  if (LICENSE_KEY) {
    loginHeaders['X-Apex-License-Key'] = LICENSE_KEY;
  }
  const loginRes = http.post(
    `${BASE_URL}/api/auth/login`,
    JSON.stringify({
      login: LOGIN,
      senha: PASSWORD,
      acceptedPrivacyTerms: true,
      consentVersion: CONSENT_VERSION
    }),
    { headers: loginHeaders }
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
  if (LICENSE_KEY) {
    headers['X-Apex-License-Key'] = LICENSE_KEY;
  }

  group('DRE Gerencial 17 Linhas', () => {
    const res = http.get(
      `${BASE_URL}/api/v1/financeiro/dre?tipoPeriodo=MENSAL&competencia=${COMPETENCIA}`,
      { headers }
    );
    check(res, { 'DRE status 200': (r) => r.status === 200 });
  });

  group('Fluxo de Caixa Painel', () => {
    const res = http.get(`${BASE_URL}/api/v1/financeiro/fluxo-caixa`, { headers });
    check(res, { 'FluxoCaixa status 200': (r) => r.status === 200 });
  });

  group('Indicadores Administrativos', () => {
    const res = http.get(
      `${BASE_URL}/api/v1/financeiro/indicadores?competencia=${COMPETENCIA}`,
      { headers }
    );
    check(res, { 'Indicadores status 200': (r) => r.status === 200 });
  });

  sleep(0.5);
}
