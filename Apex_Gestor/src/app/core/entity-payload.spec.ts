import { buildClientePayload, formModelFromRow, normalizeEntityPayload } from './entity-payload';

describe('entity-payload', () => {
  it('constroi payload de cliente no create sem idEndereco e preservando status inicial', () => {
    const payload = buildClientePayload(
      {
        nomeRazao: '  Mercado Aurora Ltda  ',
        tipoDocumento: 2,
        cpfCnpj: '12345678000199',
        telefone: '6133330000',
        status: 0,
        enderecos: [
          { idEndereco: 99, cep: ' 70000-000 ', logradouro: ' Rua A ', uf: 'DF' },
          { cep: '', logradouro: '' }
        ]
      },
      { isEdit: false }
    );

    expect(payload.nomeRazao).toBe('Mercado Aurora Ltda');
    expect(payload.tipoDocumento).toBe(2);
    expect(payload.status).toBe(0);
    expect(payload.enderecos?.length).toBe(1);
    expect(payload.enderecos?.[0].cep).toBe('70000-000');
    expect(payload.enderecos?.[0].idEndereco).toBeUndefined();
    expect((payload as Record<string, unknown>)['endereco']).toBeUndefined();
  });

  it('preserva idCliente e idEndereco no edit de cliente e suporta legado model.endereco', () => {
    const payload = normalizeEntityPayload(
      { key: 'clients' },
      {
        idCliente: 42,
        nomeRazao: 'Maria Oliveira',
        status: '',
        endereco: { idEndereco: 7, cep: '71000-000', cidade: 'Brasilia' }
      },
      { isEdit: true }
    );

    expect(payload['idCliente']).toBe(42);
    expect(payload['status']).toBe(1);
    expect((payload['enderecos'] as Array<Record<string, unknown>>)[0]['idEndereco']).toBe(7);
  });

  it('remove senha vazia apenas em edicao de users sem mutar modelo original', () => {
    const editModel = { nome: 'Ana', email: 'ana@apex.local', senha: '   ', status: 0 };
    const editPayload = normalizeEntityPayload({ key: 'users' }, editModel, { isEdit: true });
    expect('senha' in editPayload).toBeFalse();
    expect(editPayload['status']).toBe(0);
    expect(editModel.senha).toBe('   ');

    const createPayload = normalizeEntityPayload(
      { key: 'users' },
      { nome: 'Ana', email: 'ana@apex.local', senha: '' },
      { isEdit: false }
    );
    expect(createPayload['senha']).toBe('');
  });

  it('clona registro no formModelFromRow preparando cliente e despesa sem mutar origem', () => {
    const sourceClient = {
      idCliente: 5,
      nomeRazao: 'Joao',
      enderecos: [{ idEndereco: 3, cep: '70000-000' }]
    };
    const formClient = formModelFromRow({ key: 'clients' }, sourceClient);
    expect((formClient['endereco'] as Record<string, unknown>)['cep']).toBe('70000-000');
    (formClient['endereco'] as Record<string, unknown>)['cep'] = '99999-999';
    expect(sourceClient.enderecos[0].cep).toBe('70000-000');

    const formExpense = formModelFromRow(
      { key: 'expenses' },
      { idDespesa: 9, tipoDespesa: { idTipoDespesa: 4, nome: 'Energia' } }
    );
    expect(formExpense['tipoDespesaId']).toBe(4);
  });

  it('normaliza UF para 2 letras sem vazar nome do estado e ajusta CEP formatado longo', () => {
    const payload = buildClientePayload({
      nomeRazao: 'Empresa Teste',
      enderecos: [
        { cep: '70.070-100', uf: '', estado: 'Distrito Federal' },
        { cep: '01001-000', uf: 'sp', estado: 'São Paulo' }
      ]
    });

    expect(payload.enderecos?.[0].cep).toBe('70070100');
    expect(payload.enderecos?.[0].uf).toBeUndefined();
    expect(payload.enderecos?.[0].estado).toBe('Distrito Federal');
    expect(payload.enderecos?.[1].uf).toBe('SP');
  });
});
