interface Env {
  APEX_API_ORIGIN?: string;
}

const HEALTH_METHODS = new Set(['GET', 'HEAD']);

export const onRequest: PagesFunction<Env> = async (context) => {
  if (!HEALTH_METHODS.has(context.request.method)) {
    return new Response(JSON.stringify({ error: 'Method Not Allowed' }), {
      status: 405,
      headers: {
        'content-type': 'application/json',
        'cache-control': 'no-store',
        'x-robots-tag': 'noindex, nofollow'
      }
    });
  }

  const origin = (context.env.APEX_API_ORIGIN ?? '').trim().replace(/\/+$/, '');
  if (!origin || !origin.startsWith('https://')) {
    return new Response(JSON.stringify({ status: 'DOWN', reason: 'APEX_API_ORIGIN_NOT_CONFIGURED' }), {
      status: 503,
      headers: {
        'content-type': 'application/json',
        'cache-control': 'no-store',
        'x-robots-tag': 'noindex, nofollow'
      }
    });
  }

  try {
    const parsedOrigin = new URL(origin);
    const upstream = await fetch(`${parsedOrigin.origin}/actuator/health`, {
      method: context.request.method,
      headers: { accept: 'application/json' },
      redirect: 'manual'
    });
    const body = context.request.method === 'HEAD' ? null : await upstream.text();
    return new Response(body, {
      status: upstream.status,
      headers: {
        'content-type': upstream.headers.get('content-type') ?? 'application/json',
        'cache-control': 'no-store',
        'x-robots-tag': 'noindex, nofollow'
      }
    });
  } catch {
    return new Response(JSON.stringify({ status: 'DOWN' }), {
      status: 502,
      headers: {
        'content-type': 'application/json',
        'cache-control': 'no-store',
        'x-robots-tag': 'noindex, nofollow'
      }
    });
  }
};
