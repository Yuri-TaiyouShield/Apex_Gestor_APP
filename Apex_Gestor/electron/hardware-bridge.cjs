const fs = require('node:fs');
const net = require('node:net');

const ESC = 0x1b;
const GS = 0x1d;
const STX = 0x02;
const ETX = 0x03;
const ENQ = 0x05;

const CMD_INIT = Buffer.from([ESC, 0x40]);
const CMD_ALIGN_LEFT = Buffer.from([ESC, 0x61, 0x00]);
const CMD_ALIGN_CENTER = Buffer.from([ESC, 0x61, 0x01]);
const CMD_ALIGN_RIGHT = Buffer.from([ESC, 0x61, 0x02]);
const CMD_BOLD_ON = Buffer.from([ESC, 0x45, 0x01]);
const CMD_BOLD_OFF = Buffer.from([ESC, 0x45, 0x00]);
const CMD_CUT_PARTIAL = Buffer.from([GS, 0x56, 0x42, 0x00]);

function sanitizeReceiptText(value) {
  return String(value ?? '')
    .normalize('NFD')
    .replace(/[\u0300-\u036f]/g, '')
    .replace(/[^\x20-\x7E\n\r\t]/g, ' ');
}

function formatMoneyBrl(value) {
  const num = Number(value || 0);
  return `R$ ${num.toFixed(2).replace('.', ',')}`;
}

function formatReceiptQty(qty, unit) {
  const num = Number(qty || 0);
  const formatted = Number.isInteger(num)
    ? String(num)
    : num.toFixed(3).replace('.', ',');
  const cleanUnit = sanitizeReceiptText(unit || '').trim();
  return cleanUnit ? `${formatted} ${cleanUnit}` : formatted;
}

function buildQrCodeBuffer(data, moduleSize = 5) {
  const clean = sanitizeReceiptText(data).trim();
  if (!clean) {
    return null;
  }
  const payload = Buffer.from(clean, 'ascii');
  const storeLen = payload.length + 3;
  const pL = storeLen & 0xff;
  const pH = (storeLen >> 8) & 0xff;
  const sizeByte = Math.max(2, Math.min(Number(moduleSize) || 5, 8));
  return Buffer.concat([
    Buffer.from([GS, 0x28, 0x6b, 0x04, 0x00, 0x31, 0x41, 0x32, 0x00]),
    Buffer.from([GS, 0x28, 0x6b, 0x03, 0x00, 0x31, 0x43, sizeByte]),
    Buffer.from([GS, 0x28, 0x6b, 0x03, 0x00, 0x31, 0x45, 0x31]),
    Buffer.from([GS, 0x28, 0x6b, pL, pH, 0x31, 0x50, 0x30]),
    payload,
    Buffer.from([GS, 0x28, 0x6b, 0x03, 0x00, 0x31, 0x51, 0x30])
  ]);
}

function padColumns(left, right, width = 42) {
  const l = sanitizeReceiptText(left);
  const r = sanitizeReceiptText(right);
  const gap = Math.max(1, width - l.length - r.length);
  return `${l.slice(0, Math.max(1, width - r.length - 1))}${' '.repeat(gap)}${r}`;
}

function buildCashDrawerKickBuffer(pin = 0, onTime = 0x19, offTime = 0xfa) {
  return Buffer.from([ESC, 0x70, pin ? 1 : 0, onTime & 0xff, offTime & 0xff]);
}

function buildEscPosReceiptBuffer(payload = {}) {
  const width = Math.max(32, Math.min(Number(payload.columns) || 42, 48));
  const divider = '-'.repeat(width);
  const chunks = [CMD_INIT];
  const previewLines = [];

  const pushLine = (text, align = 'left', bold = false) => {
    const clean = sanitizeReceiptText(text);
    if (align === 'center') {
      chunks.push(CMD_ALIGN_CENTER);
    } else if (align === 'right') {
      chunks.push(CMD_ALIGN_RIGHT);
    } else {
      chunks.push(CMD_ALIGN_LEFT);
    }
    if (bold) {
      chunks.push(CMD_BOLD_ON);
    }
    chunks.push(Buffer.from(`${clean}\n`, 'ascii'));
    if (bold) {
      chunks.push(CMD_BOLD_OFF);
    }
    previewLines.push(clean);
  };

  if (typeof payload.rawText === 'string' && payload.rawText.trim()) {
    for (const line of payload.rawText.split(/\r?\n/)) {
      pushLine(line);
    }
  } else {
    const header = payload.header || {};
    if (header.companyName) {
      pushLine(header.companyName, 'center', true);
    }
    if (header.cnpj) {
      pushLine(`CNPJ: ${header.cnpj}`, 'center');
    }
    if (header.address) {
      pushLine(header.address, 'center');
    }
    if (payload.secondCopy) {
      pushLine('*** 2a VIA ***', 'center', true);
    }
    if (header.title) {
      pushLine(header.title, 'center', true);
    }
    if (payload.fiscalNotice) {
      pushLine(payload.fiscalNotice, 'center');
    }
    pushLine(divider);

    if (header.documentNumber || header.issuedAt) {
      pushLine(padColumns(header.documentNumber ? `Doc: ${header.documentNumber}` : 'Documento', header.issuedAt || '', width));
    }
    if (header.sellerName) {
      pushLine(`Vendedor: ${header.sellerName}`);
    }
    if (payload.clientName) {
      pushLine(`Cliente: ${payload.clientName}`);
    }
    if (payload.clientDocument) {
      pushLine(`CPF/CNPJ: ${payload.clientDocument}`);
    }
    if (payload.validUntil) {
      pushLine(`Validade: ${payload.validUntil}`);
    }
    if (header.documentNumber || header.issuedAt || header.sellerName || payload.clientName || payload.validUntil) {
      pushLine(divider);
    }

    const items = Array.isArray(payload.items) ? payload.items : [];
    for (const item of items) {
      const qty = Number(item.quantity ?? item.quantidade ?? 1);
      const unit = item.unit || item.unidadeMedida || 'UN';
      const unitPrice = Number(item.unitPrice ?? item.precoUnitario ?? 0);
      const discount = Number(item.discount ?? 0);
      const total = Number(item.total ?? qty * unitPrice);
      const name = String(item.name ?? item.nome ?? 'Item');
      pushLine(name, 'left', false);
      pushLine(padColumns(`  ${formatReceiptQty(qty, unit)} x ${formatMoneyBrl(unitPrice)}`, formatMoneyBrl(total), width));
      if (discount > 0) {
        pushLine(padColumns('  Desconto item', `-${formatMoneyBrl(discount)}`, width));
      }
    }

    pushLine(divider);
    if (payload.subtotal !== undefined) {
      pushLine(padColumns('SUBTOTAL', formatMoneyBrl(payload.subtotal), width));
    }
    if (Number(payload.discount || 0) > 0) {
      pushLine(padColumns('DESCONTO', `-${formatMoneyBrl(payload.discount)}`, width));
    }
    if (Number(payload.freight || 0) > 0) {
      pushLine(padColumns('FRETE', formatMoneyBrl(payload.freight), width));
    }
    pushLine(padColumns('TOTAL', formatMoneyBrl(payload.total ?? 0), width), 'left', true);

    const payments = Array.isArray(payload.payments) ? payload.payments : [];
    for (const payment of payments) {
      pushLine(padColumns(payment.method || payment.formaPagamento || 'Pagamento', formatMoneyBrl(payment.amount ?? payment.valor ?? 0), width));
    }

    if (Number(payload.change || 0) > 0) {
      pushLine(padColumns('TROCO', formatMoneyBrl(payload.change), width));
    }

    if (payload.observations) {
      pushLine(divider);
      pushLine(`Obs: ${payload.observations}`);
    }

    if (payload.qrCodeData) {
      const qrBuf = buildQrCodeBuffer(payload.qrCodeData);
      if (qrBuf) {
        pushLine(divider);
        chunks.push(CMD_ALIGN_CENTER);
        chunks.push(qrBuf);
        chunks.push(CMD_ALIGN_LEFT);
        previewLines.push(`[QR: ${sanitizeReceiptText(payload.qrCodeData).trim()}]`);
      }
    }

    if (payload.footer) {
      pushLine(divider);
      for (const line of String(payload.footer).split(/\r?\n/)) {
        pushLine(line, 'center');
      }
    }
  }

  chunks.push(Buffer.from('\n\n\n', 'ascii'));
  if (payload.cut !== false) {
    chunks.push(CMD_CUT_PARTIAL);
  }
  if (payload.openDrawer) {
    chunks.push(buildCashDrawerKickBuffer());
  }

  return {
    buffer: Buffer.concat(chunks),
    previewText: previewLines.join('\n')
  };
}

function normalizeScaleNumber(rawDigits, hasDecimalSeparator) {
  if (hasDecimalSeparator) {
    return Number.parseFloat(rawDigits.replace(',', '.'));
  }
  const intVal = Number.parseInt(rawDigits, 10);
  if (Number.isNaN(intVal)) {
    return Number.NaN;
  }
  return intVal / 1000;
}

function parseScaleFrame(rawInput, protocol = 'auto') {
  const rawBuffer = Buffer.isBuffer(rawInput) ? rawInput : Buffer.from(String(rawInput ?? ''), 'utf8');
  const rawString = rawBuffer.toString('ascii');
  const cleaned = rawString
    .replace(new RegExp(`[\\x00-\\x1f\\x7f]`, 'g'), ' ')
    .trim();

  if (!cleaned) {
    return { ok: false, protocol: 'unknown', weightKg: 0, weightGrams: 0, stable: false, unit: 'kg', error: 'EMPTY_FRAME', raw: cleaned };
  }

  if (/^(?:IIIII|NNNNN|SSSSS|ERR|OVER|UNDER|-+)/i.test(cleaned) || /\b(?:IIIII|SSSSS|NNNNN)\b/.test(cleaned)) {
    return { ok: false, protocol: protocol === 'auto' ? 'toledo' : protocol, weightKg: 0, weightGrams: 0, stable: false, unit: 'kg', error: 'UNSTABLE_OR_OVERLOAD', raw: cleaned };
  }

  const hasStx = rawBuffer.includes(STX);
  const hasEtx = rawBuffer.includes(ETX);
  let detectedProtocol = protocol;

  if (detectedProtocol === 'auto') {
    if (cleaned.includes('*') || cleaned.includes(',')) {
      detectedProtocol = 'urano';
    } else if (hasStx && hasEtx) {
      detectedProtocol = 'filizola';
    } else {
      detectedProtocol = 'toledo';
    }
  }

  const stable = !/\bUS\b|\bUNSTABLE\b|\?/i.test(cleaned);

  // Supports Toledo/Filizola/Urano frames: "ST,GS,+001.250kg", "*001,250", "P001.250", "01250", "1.250 kg"
  const match = /([+-]?\d{1,6}(?:[.,]\d{1,3})?)\s*(kg|g)?/i.exec(cleaned);
  if (!match) {
    return { ok: false, protocol: detectedProtocol, weightKg: 0, weightGrams: 0, stable: false, unit: 'kg', error: 'UNPARSEABLE_FRAME', raw: cleaned };
  }

  const numericToken = match[1];
  const unitToken = (match[2] || '').toLowerCase();
  const hasSep = numericToken.includes('.') || numericToken.includes(',');
  let weightKg = normalizeScaleNumber(numericToken, hasSep);

  if (!Number.isFinite(weightKg) || weightKg < 0) {
    return { ok: false, protocol: detectedProtocol, weightKg: 0, weightGrams: 0, stable: false, unit: 'kg', error: 'NEGATIVE_OR_INVALID_WEIGHT', raw: cleaned };
  }

  if (unitToken === 'g' && hasSep) {
    weightKg = weightKg / 1000;
  } else if (unitToken === 'g' && !hasSep) {
    weightKg = Number.parseInt(numericToken, 10) / 1000;
  }

  const weightGrams = Math.round(weightKg * 1000);
  const roundedKg = Number((weightGrams / 1000).toFixed(3));

  return {
    ok: true,
    protocol: detectedProtocol,
    weightKg: roundedKg,
    weightGrams,
    stable,
    unit: 'kg',
    raw: cleaned
  };
}

function validateEan13CheckDigit(code) {
  if (!/^\d{13}$/.test(code)) {
    return false;
  }
  let sum = 0;
  for (let i = 0; i < 12; i++) {
    const digit = Number(code[i]);
    sum += i % 2 === 0 ? digit : digit * 3;
  }
  const expected = (10 - (sum % 10)) % 10;
  return expected === Number(code[12]);
}

function parseBarcodePayload(rawScan, { scaleCodeLength = 4, scaleMode = 'weight' } = {}) {
  const code = String(rawScan || '').trim();
  if (!code) {
    return { ok: false, raw: code, error: 'EMPTY_BARCODE' };
  }

  if (/^\d{13}$/.test(code)) {
    const validCheck = validateEan13CheckDigit(code);
    if (code.startsWith('2')) {
      const codeLen = Math.max(4, Math.min(Number(scaleCodeLength) || 4, 6));
      const productCode = code.slice(1, 1 + codeLen);
      const valueDigits = code.slice(1 + codeLen, 12);
      const parsedInt = Number.parseInt(valueDigits, 10);
      return {
        ok: true,
        format: 'EAN13_SCALE',
        validCheckDigit: validCheck,
        isScaleLabel: true,
        productCode,
        weightKg: scaleMode === 'weight' ? Number((parsedInt / 1000).toFixed(3)) : null,
        totalPrice: scaleMode === 'price' ? Number((parsedInt / 100).toFixed(2)) : null,
        raw: code
      };
    }

    return {
      ok: true,
      format: 'EAN13',
      validCheckDigit: validCheck,
      isScaleLabel: false,
      raw: code
    };
  }

  return {
    ok: true,
    format: /^\d{8}$/.test(code) ? 'EAN8' : 'CODE128',
    validCheckDigit: true,
    isScaleLabel: false,
    raw: code
  };
}

function sendTcpPayload(host, port, buffer, { timeoutMs = 2500, readResponse = false } = {}) {
  return new Promise((resolve, reject) => {
    const socket = new net.Socket();
    const chunks = [];
    let settled = false;

    const finish = (err, data) => {
      if (settled) {
        return;
      }
      settled = true;
      socket.destroy();
      if (err) {
        reject(err);
      } else {
        resolve(data);
      }
    };

    socket.setTimeout(timeoutMs);
    socket.once('timeout', () => finish(new Error(`Timeout comunicando com ${host}:${port}`)));
    socket.once('error', (err) => finish(err));

    if (readResponse) {
      socket.on('data', (chunk) => {
        chunks.push(chunk);
        if (chunk.includes(0x0d) || chunk.includes(ETX) || Buffer.concat(chunks).length >= 32) {
          finish(null, Buffer.concat(chunks));
        }
      });
    }

    socket.connect(Number(port) || 9100, host, () => {
      socket.write(buffer, (writeErr) => {
        if (writeErr) {
          finish(writeErr);
          return;
        }
        if (!readResponse) {
          socket.end(() => finish(null, Buffer.alloc(0)));
        }
      });
    });
  });
}

async function printReceipt(options = {}) {
  const { transport = 'simulation', host, port = 9100, devicePath, receipt = {} } = options;
  const { buffer, previewText } = buildEscPosReceiptBuffer(receipt);

  if (transport === 'tcp' && host) {
    await sendTcpPayload(host, port, buffer, { timeoutMs: options.timeoutMs || 3000 });
    return {
      ok: true,
      mode: 'tcp',
      bytesWritten: buffer.length,
      previewText,
      rawBase64: buffer.toString('base64'),
      timestamp: Date.now()
    };
  }

  if (transport === 'serial' && devicePath) {
    fs.writeFileSync(devicePath, buffer);
    return {
      ok: true,
      mode: 'serial',
      bytesWritten: buffer.length,
      previewText,
      rawBase64: buffer.toString('base64'),
      timestamp: Date.now()
    };
  }

  return {
    ok: true,
    mode: 'simulation',
    bytesWritten: buffer.length,
    previewText,
    rawBase64: buffer.toString('base64'),
    timestamp: Date.now()
  };
}

async function openCashDrawer(options = {}) {
  const { transport = 'simulation', host, port = 9100, devicePath, pin = 0 } = options;
  const buffer = buildCashDrawerKickBuffer(pin);

  if (transport === 'tcp' && host) {
    await sendTcpPayload(host, port, buffer, { timeoutMs: options.timeoutMs || 2000 });
    return { ok: true, mode: 'tcp', commandHex: buffer.toString('hex'), timestamp: Date.now() };
  }

  if (transport === 'serial' && devicePath) {
    fs.writeFileSync(devicePath, buffer);
    return { ok: true, mode: 'serial', commandHex: buffer.toString('hex'), timestamp: Date.now() };
  }

  return { ok: true, mode: 'simulation', commandHex: buffer.toString('hex'), timestamp: Date.now() };
}

async function readScaleWeight(options = {}) {
  const {
    transport = 'simulation',
    host,
    port = 4001,
    protocol = 'auto',
    simulatedWeightKg = 1.25,
    simulatedRawFrame
  } = options;

  if (transport === 'tcp' && host) {
    const response = await sendTcpPayload(host, port, Buffer.from([ENQ]), {
      timeoutMs: options.timeoutMs || 2500,
      readResponse: true
    });
    return {
      mode: 'tcp',
      ...parseScaleFrame(response, protocol),
      timestamp: Date.now()
    };
  }

  const rawFrame = simulatedRawFrame || `\x02${String(Math.round(Number(simulatedWeightKg || 0) * 1000)).padStart(5, '0')}\r`;
  return {
    mode: 'simulation',
    ...parseScaleFrame(rawFrame, protocol),
    timestamp: Date.now()
  };
}

async function probeHardware(config = {}) {
  const checks = {
    printer: { status: 'simulation', reachable: false, detail: 'Modo simulacao seguro ativo' },
    scale: { status: 'simulation', reachable: false, detail: 'Modo simulacao seguro ativo' },
    cashDrawer: { status: 'simulation', reachable: false, detail: 'Acionamento ESC/POS via impressora/simulacao' },
    barcodeScanner: { status: 'ready', reachable: true, detail: 'HID Keyboard wedge / parser EAN-13 ativo' }
  };

  if (config.printerHost) {
    try {
      await sendTcpPayload(config.printerHost, config.printerPort || 9100, Buffer.alloc(0), { timeoutMs: 1200 });
      checks.printer = { status: 'connected', reachable: true, detail: `${config.printerHost}:${config.printerPort || 9100}` };
      checks.cashDrawer = { status: 'connected', reachable: true, detail: 'Via impressora TCP ESC/POS' };
    } catch (err) {
      checks.printer = { status: 'unreachable', reachable: false, detail: err.message };
    }
  }

  if (config.scaleHost) {
    try {
      await sendTcpPayload(config.scaleHost, config.scalePort || 4001, Buffer.alloc(0), { timeoutMs: 1200 });
      checks.scale = { status: 'connected', reachable: true, detail: `${config.scaleHost}:${config.scalePort || 4001}` };
    } catch (err) {
      checks.scale = { status: 'unreachable', reachable: false, detail: err.message };
    }
  }

  return {
    checkedAt: Date.now(),
    checks
  };
}

module.exports = {
  buildCashDrawerKickBuffer,
  buildEscPosReceiptBuffer,
  parseScaleFrame,
  parseBarcodePayload,
  printReceipt,
  openCashDrawer,
  readScaleWeight,
  probeHardware
};
