interface Env {
  APEX_API_ORIGIN?: string;
}

const ALLOWED_METHODS = new Set(['GET', 'HEAD', 'POST', 'PUT', 'PATCH', 'DELETE', 'OPTIONS']);
const HEALTH_METHODS = new Set(['GET', 'HEAD']);
const STRIPPED_REQUEST_HEADERS = new Set([
  'host',
  'connection',
  'keep-alive',
  'transfer-encoding',
  'te',
  'trailer',
  'upgrade',
  'cf-connecting-ip',
  'cf-ipcountry',
  'cf-ray',
  'cf-visitor',
  'forwarded',
  'x-forwarded-for',
  'x-forwarded-host',
  'x-forwarded-port',
  'x-forwarded-proto',
  'x-forwarded-prefix',
  'x-real-ip'
]);

function jsonError(payload: Record<string, string>, status: number): Response {
  return new Response(JSON.stringify(payload), {
    status,
    headers: {
      'content-type': 'application/json',
      'cache-control': 'no-store',
      'x-robots-tag': 'noindex, nofollow'
    }
  });
}

export const onRequest: PagesFunction<Env> = async (context) => {
  const { request, env } = context;

  if (!ALLOWED_METHODS.has(request.method)) {
    return jsonError({ error: 'Method Not Allowed' }, 405);
  }

  const rawOrigin = (env.APEX_API_ORIGIN ?? '').trim().replace(/\/+$/, '');
  if (!rawOrigin || !rawOrigin.startsWith('https://')) {
    return jsonError({ error: 'APEX_API_ORIGIN nao configurado com HTTPS.' }, 503);
  }

  try {
    const parsedOrigin = new URL(rawOrigin);
    const incomingUrl = new URL(request.url);
    const isApiRoute = incomingUrl.pathname.startsWith('/api/');
    const isHealthRoute = incomingUrl.pathname === '/actuator/health';

    if (!isApiRoute && !isHealthRoute) {
      return jsonError({ error: 'Rota nao permitida no proxy.' }, 403);
    }

    if (isHealthRoute && !HEALTH_METHODS.has(request.method)) {
      return jsonError({ error: 'Method Not Allowed' }, 405);
    }

    const targetUrl = new URL(`${incomingUrl.pathname}${incomingUrl.search}`, parsedOrigin.origin);
    if (targetUrl.origin !== parsedOrigin.origin) {
      return jsonError({ error: 'Destino invalido.' }, 403);
    }

    const forwardHeaders = new Headers();
    request.headers.forEach((value, key) => {
      if (!STRIPPED_REQUEST_HEADERS.has(key.toLowerCase())) {
        forwardHeaders.set(key, value);
      }
    });
    forwardHeaders.set('x-forwarded-host', incomingUrl.host);
    forwardHeaders.set('x-forwarded-proto', 'https');

    const init: RequestInit = {
      method: request.method,
      headers: forwardHeaders,
      redirect: 'manual'
    };

    if (request.method !== 'GET' && request.method !== 'HEAD') {
      init.body = request.body;
    }

    const upstream = await fetch(targetUrl.toString(), init);
    const responseHeaders = new Headers(upstream.headers);
    responseHeaders.set('x-robots-tag', 'noindex, nofollow');
    if (isHealthRoute) {
      responseHeaders.set('cache-control', 'no-store');
    }
    responseHeaders.delete('set-cookie');
    return new Response(upstream.body, {
      status: upstream.status,
      statusText: upstream.statusText,
      headers: responseHeaders
    });
  } catch {
    return jsonError({ error: 'Backend remoto indisponivel no momento.' }, 502);
  }
};
