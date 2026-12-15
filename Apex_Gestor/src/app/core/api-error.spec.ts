import { flattenApiErrorMessages, normalizeViolationField, parseApiError } from './api-error';

describe('api-error', () => {
  it('interpreta ProblemDetail RFC 7807 com violations e normaliza indices de arrays', () => {
    const parsed = parseApiError({
      status: 400,
      error: {
        title: 'Dados invalidos',
        detail: 'Revise os campos destacados e tente novamente.',
        code: 'VALIDATION_FAILED',
        traceId: 'req-42',
        violations: [
          'nomeRazao: Nome ou razao social e obrigatorio',
          'enderecos[0].cep: CEP invalido'
        ]
      }
    });

    expect(parsed.status).toBe(400);
    expect(parsed.title).toBe('Dados invalidos');
    expect(parsed.message).toBe('Revise os campos destacados e tente novamente.');
    expect(parsed.code).toBe('VALIDATION_FAILED');
    expect(parsed.traceId).toBe('req-42');
    expect(parsed.isNetworkError).toBeFalse();
    expect(parsed.fieldErrors['nomeRazao']).toBe('Nome ou razao social e obrigatorio');
    expect(parsed.fieldErrors['enderecos.0.cep']).toBe('CEP invalido');
    expect(flattenApiErrorMessages(parsed)).toEqual([
      'Revise os campos destacados e tente novamente.',
      'nomeRazao: Nome ou razao social e obrigatorio',
      'enderecos[0].cep: CEP invalido'
    ]);
  });

  it('interpreta erro de rede (status 0) com fallback amigavel e header lowercase x-trace-id', () => {
    const parsed = parseApiError({
      status: 0,
      headers: { get: (name: string) => (name === 'x-trace-id' ? 'trace-low' : null) },
      error: null
    }, 'Servidor indisponivel.');
    expect(parsed.isNetworkError).toBeTrue();
    expect(parsed.status).toBe(0);
    expect(parsed.traceId).toBe('trace-low');
    expect(parsed.title).toBe('Sem conexão com o servidor');
    expect(parsed.message).toBe('Servidor indisponivel.');
    expect(parsed.fieldErrors).toEqual({});
  });

  it('suporta body JSON serializado em string, fieldErrors explicitos e acumulacao por campo', () => {
    const jsonStringErr = parseApiError({
      status: 422,
      error: JSON.stringify({
        fieldErrors: { 'itens[0].quantidade': 'Quantidade invalida', ' ': 'ignorada' },
        violations: [
          'sem-dois-pontos',
          ': sem-campo',
          'itens[0].quantidade: Deve ser positiva',
          'valor:  '
        ]
      })
    });
    expect(jsonStringErr.title).toBe('Regra de negócio não atendida');
    expect(jsonStringErr.fieldErrors['itens.0.quantidade']).toBe('Quantidade invalida; Deve ser positiva');
    expect(jsonStringErr.message).toBe('Quantidade invalida; Deve ser positiva');

    const malformedJson = parseApiError({
      status: 400,
      error: '{malformed json}'
    });
    expect(malformedJson.message).toBe('{malformed json}');

    const unknownStatus = parseApiError({
      status: 418,
      error: 'Erro de texto simples'
    });
    expect(unknownStatus.title).toBe('Operação não concluída');
    expect(unknownStatus.message).toBe('Erro de texto simples');
  });

  it('suporta payload de filtro de seguranca ou licenca e valores nao-objeto', () => {
    const forbidden = parseApiError({
      status: 403,
      error: { message: 'Permissao CUSTOMER_UPDATE exigida.' }
    });
    expect(forbidden.status).toBe(403);
    expect(forbidden.title).toBe('Acesso negado');
    expect(forbidden.message).toBe('Permissao CUSTOMER_UPDATE exigida.');

    const unlicensed = parseApiError({
      status: 402,
      error: { motivoBloqueio: 'Modulo nao contratado no plano atual.' }
    });
    expect(unlicensed.status).toBe(402);
    expect(unlicensed.message).toBe('Modulo nao contratado no plano atual.');

    const nonObject = parseApiError('falha desconhecida');
    expect(nonObject.status).toBe(0);
    expect(nonObject.isNetworkError).toBeTrue();

    const longText = parseApiError({ status: 400, error: 'x'.repeat(350) }, 'Fallback padrao');
    expect(longText.message).toBe('Fallback padrao');
  });

  it('normaliza caminhos aninhados de campos e deduplica flattenApiErrorMessages', () => {
    expect(normalizeViolationField(' enderecos[12].logradouro ')).toBe('enderecos.12.logradouro');
    expect(flattenApiErrorMessages({
      status: 400,
      title: 'T',
      message: 'Erro X',
      violations: ['Erro X', '  ', 'Campo Y: obrigatorio'],
      fieldErrors: {},
      isNetworkError: false
    })).toEqual(['Erro X', 'Campo Y: obrigatorio']);
  });

  it('sanitiza HTML bruto e stacktraces em respostas 5xx sem expor detalhes internos', () => {
    const parsedHtml = parseApiError({
      status: 502,
      headers: { get: (name: string) => (name === 'X-Trace-Id' ? 'trace-gw-502' : null) },
      error: '<html><body><h1>502 Bad Gateway</h1><p>nginx/1.25</p></body></html>'
    });

    expect(parsedHtml.status).toBe(502);
    expect(parsedHtml.traceId).toBe('trace-gw-502');
    expect(parsedHtml.message).not.toContain('<html>');
    expect(parsedHtml.message).not.toContain('nginx');

    const parsedStack = parseApiError({
      status: 500,
      error: {
        title: 'Internal Server Error',
        detail: 'NullPointerException at br.com.apex.Service.run(Service.java:42)',
        trace: 'java.lang.NullPointerException: boom\n\tat org.springframework.web...'
      }
    });

    expect(parsedStack.status).toBe(500);
    expect(parsedStack.message).not.toContain('NullPointerException');
    expect(parsedStack.message).not.toContain('br.com.apex');
    expect(parsedStack.fieldErrors).toEqual({});
  });
});
