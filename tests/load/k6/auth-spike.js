import http from 'k6/http';
import { check, sleep } from 'k6';
import { Counter } from 'k6/metrics';

const BASE_URL = __ENV.APEX_BASE_URL || 'http://127.0.0.1:8080';
const LOGIN = __ENV.APEX_K6_USER || 'v5_vendedor';
const PASSWORD = __ENV.APEX_K6_PASSWORD || 'WrongPassword#K6Test';
const CONSENT_VERSION = __ENV.APEX_K6_CONSENT_VERSION || '2026-01';

const rateLimitedCount = new Counter('auth_429_rate_limited');
const validRetryAfterCount = new Counter('auth_429_with_retry_after');

export const options = {
  scenarios: {
    auth_spike: {
      executor: 'ramping-arrival-rate',
      startRate: 5,
      timeUnit: '1s',
      preAllocatedVUs: 20,
      maxVUs: 60,
      stages: [
        { duration: '10s', target: 30 },
        { duration: '15s', target: 60 },
        { duration: '10s', target: 0 }
      ]
    }
  },
  thresholds: {
    http_req_duration: ['p(95)<500'],
    auth_429_rate_limited: ['count>0'],
    auth_429_with_retry_after: ['count>0']
  }
};

export default function () {
  const res = http.post(
    `${BASE_URL}/api/auth/login`,
    JSON.stringify({
      login: LOGIN,
      senha: PASSWORD,
      acceptedPrivacyTerms: true,
      consentVersion: CONSENT_VERSION
    }),
    { headers: { 'Content-Type': 'application/json' } }
  );

  check(res, {
    'returns 401 or 429 cleanly (never 5xx)': (r) => r.status === 401 || r.status === 429
  });

  if (res.status === 429) {
    rateLimitedCount.add(1);
    const retryAfter = res.headers['Retry-After'] || res.headers['retry-after'];
    const okRetry = check(res, {
      '429 includes Retry-After header': () => Boolean(retryAfter && Number(retryAfter) > 0),
      '429 body is problem+json': (r) =>
        (r.headers['Content-Type'] || '').includes('application/problem+json') ||
        (r.headers['Content-Type'] || '').includes('application/json')
    });
    if (okRetry) {
      validRetryAfterCount.add(1);
    }
  }

  sleep(0.05);
}
