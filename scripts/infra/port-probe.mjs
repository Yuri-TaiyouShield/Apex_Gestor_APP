import net from 'node:net';

/**
 * Checks whether a TCP endpoint is already accepting connections.
 */
export function isTcpPortOpen(port, host = '127.0.0.1', timeoutMs = 1000, signal = null) {
  return new Promise((resolve) => {
    if (signal?.aborted) {
      resolve(false);
      return;
    }
    const socket = new net.Socket();
    let settled = false;
    const onAbort = () => finish(false);
    const finish = (open) => {
      if (settled) return;
      settled = true;
      if (signal) signal.removeEventListener('abort', onAbort);
      socket.destroy();
      resolve(open);
    };
    if (signal) {
      signal.addEventListener('abort', onAbort, { once: true });
    }
    socket.setTimeout(timeoutMs);
    socket.once('connect', () => finish(true));
    socket.once('timeout', () => finish(false));
    socket.once('error', () => finish(false));
    socket.connect(port, host);
  });
}

/**
 * Checks whether binding a port on host succeeds (detects listeners even if bound on 0.0.0.0 or another local socket).
 */
export function canBindTcpPort(port, host = '127.0.0.1') {
  return new Promise((resolve) => {
    const server = net.createServer();
    server.unref();
    server.once('error', (err) => {
      resolve({ bindable: false, code: err.code || 'BIND_ERROR', message: err.message });
    });
    server.listen({ port, host, exclusive: true }, () => {
      server.close(() => resolve({ bindable: true, code: null, message: null }));
    });
  });
}

export async function isPortAvailableForHostBind(port, options = {}) {
  const bindProbe = options.bindProbe || canBindTcpPort;
  const connectProbe = options.connectProbe || isTcpPortOpen;

  const v4 = await bindProbe(port, '127.0.0.1');
  if (!v4.bindable) {
    return { available: false, reason: v4.code || 'IN_USE' };
  }
  const openV4 = await connectProbe(port, '127.0.0.1', options.timeoutMs ?? 500);
  if (openV4) {
    return { available: false, reason: 'LISTENING' };
  }
  const openV6 = await connectProbe(port, '::1', options.timeoutMs ?? 300);
  if (openV6) {
    return { available: false, reason: 'LISTENING_V6' };
  }
  return { available: true, reason: null };
}

/**
 * Finds the first free TCP port starting at startPort, avoiding reserved ports (e.g. native MySQL84 on 3306).
 */
export async function findNextAvailablePort(startPort, options = {}) {
  const maxAttempts = options.maxAttempts ?? 40;
  const reserved = new Set([3306, ...(options.reservedPorts || [])]);
  const checkFn = options.availabilityCheck || isPortAvailableForHostBind;

  for (let offset = 0; offset < maxAttempts; offset++) {
    const candidate = startPort + offset;
    if (candidate < 1) {
      continue;
    }
    if (candidate > 65535) {
      break;
    }
    if (reserved.has(candidate)) {
      continue;
    }
    const status = await checkFn(candidate, options);
    if (status.available) {
      return candidate;
    }
  }

  // Fallback to OS-assigned ephemeral free port if linear scan hits 65535 or Windows excluded port ranges.
  if (checkFn === isPortAvailableForHostBind) {
    for (let i = 0; i < 8; i++) {
      const assigned = await new Promise((resolve) => {
        const srv = net.createServer();
        srv.unref();
        srv.once('error', () => resolve(null));
        srv.listen({ port: 0, host: '127.0.0.1', exclusive: true }, () => {
          const addr = srv.address();
          const port = typeof addr === 'object' && addr ? addr.port : null;
          srv.close(() => resolve(port));
        });
      });
      if (assigned && !reserved.has(assigned)) {
        return assigned;
      }
    }
  }
  return null;
}

/**
 * Resolves port conflicts across required services, auto-reassigning only when allowAutoPort=true.
 */
export async function resolveHostPorts(requestedPorts, options = {}) {
  const allowAutoPort = Boolean(options.allowAutoPort);
  const checkFn = options.availabilityCheck || isPortAvailableForHostBind;
  const allocated = new Set([3306, ...(options.reservedPorts || [])]);
  const resolved = {};
  const reassignments = [];
  const conflicts = [];

  for (const [service, port] of Object.entries(requestedPorts || {})) {
    if (port === null || port === undefined) {
      resolved[service] = null;
      continue;
    }
    if (service === 'db' && options.dbMode === 'native') {
      allocated.add(port);
      resolved[service] = port;
      continue;
    }

    const alreadyAllocated = allocated.has(port);
    const probe = alreadyAllocated ? { available: false, reason: 'RESERVED_OR_DUPLICATE' } : await checkFn(port, options);

    if (probe.available) {
      allocated.add(port);
      resolved[service] = port;
      continue;
    }

    if (!allowAutoPort) {
      conflicts.push({
        service,
        port,
        reason: probe.reason || 'IN_USE',
        remediation: `Libere a porta ${port} ou execute novamente com --auto-port.`
      });
      resolved[service] = port;
      continue;
    }

    const alt = await findNextAvailablePort(port + 1, {
      ...options,
      reservedPorts: [...allocated],
      availabilityCheck: checkFn
    });
    if (alt === null) {
      conflicts.push({
        service,
        port,
        reason: 'NO_FREE_PORT',
        remediation: `Nenhuma porta livre encontrada a partir de ${port + 1}.`
      });
      resolved[service] = port;
      continue;
    }
    allocated.add(alt);
    resolved[service] = alt;
    reassignments.push({ service, from: port, to: alt, reason: probe.reason || 'IN_USE' });
  }

  return {
    ok: conflicts.length === 0,
    ports: resolved,
    reassignments,
    conflicts
  };
}
