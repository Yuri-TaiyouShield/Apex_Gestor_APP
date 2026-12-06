import http from 'k6/http';
import { check, sleep } from 'k6';
import { Rate, Trend } from 'k6/metrics';

const BASE_URL = __ENV.APEX_BASE_URL || 'http://127.0.0.1:8080';
const LOGIN = __ENV.APEX_K6_USER || 'v5_dono';
const PASSWORD = __ENV.APEX_K6_PASSWORD || 'Apex@2026';
const CONSENT_VERSION = __ENV.APEX_K6_CONSENT_VERSION || '2026-01';
const FILIAL_ID = __ENV.APEX_K6_FILIAL_ID || '1';
const CLIENTE_ID = Number(__ENV.APEX_K6_CLIENTE_ID || '1');
const CONDICAO_PAGAMENTO_ID = Number(__ENV.APEX_K6_CONDICAO_PAGAMENTO_ID || '1');
const PRODUTO_ID = Number(__ENV.APEX_K6_PRODUTO_ID || '1');
const LICENSE_KEY = __ENV.APEX_K6_LICENSE_KEY || '';

const checkoutDuration = new Trend('pdv_checkout_duration', true);
const checkoutErrors = new Rate('pdv_checkout_errors');

export const options = {
  stages: [
    { duration: '20s', target: 10 },
    { duration: '40s', target: 50 },
    { duration: '40s', target: 100 },
    { duration: '20s', target: 0 }
  ],
  thresholds: {
    http_req_duration: ['p(95)<500'],
    http_req_failed: ['rate<0.01'],
    pdv_checkout_duration: ['p(95)<500'],
    pdv_checkout_errors: ['rate<0.01']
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

function uuidv4() {
  return 'xxxxxxxx-xxxx-4xxx-yxxx-xxxxxxxxxxxx'.replace(/[xy]/g, (c) => {
    const r = Math.floor(Math.random() * 16);
    const v = c === 'x' ? r : (r & 0x3) | 0x8;
    return v.toString(16);
  });
}

export default function (data) {
  const idemKey = `k6-pdv-${__VU}-${__ITER}-${uuidv4()}`;
  const headers = {
    'Content-Type': 'application/json',
    Authorization: `Bearer ${data.token}`,
    'X-Filial-Id': FILIAL_ID,
    'Idempotency-Key': idemKey
  };
  if (LICENSE_KEY) {
    headers['X-Apex-License-Key'] = LICENSE_KEY;
  }

  const payload = JSON.stringify({
    clienteId: CLIENTE_ID,
    condicaoPagamentoId: CONDICAO_PAGAMENTO_ID,
    itens: [{ produtoId: PRODUTO_ID, quantidade: 1 }],
    observacao: `k6 load vu=${__VU} iter=${__ITER}`
  });

  const start = Date.now();
  const res = http.post(`${BASE_URL}/api/v1/vendas`, payload, { headers });
  checkoutDuration.add(Date.now() - start);

  const ok = check(res, {
    'status is 200 or 201': (r) => r.status === 200 || r.status === 201,
    'has sale id': (r) => {
      try {
        const json = r.json();
        return Boolean(json && json.idVenda);
      } catch (_e) {
        return false;
      }
    }
  });
  checkoutErrors.add(!ok);
  sleep(0.5);
}
