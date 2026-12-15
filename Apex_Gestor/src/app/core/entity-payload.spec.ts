import {
  buildClientePayload,
  buildDespesaPayload,
  buildFornecedorPayload,
  buildProdutoPayload,
  buildUsuarioPayload,
  cleanOptionalText,
  formModelFromRow,
  normalizeCep,
  normalizeEntityPayload,
  normalizeUf,
  resolveStatusValue,
  toOptionalPositiveInt
} from './entity-payload';

describe('entity-payload', () => {
  it('constroi payload de cliente no create sem idEndereco e preservando status inicial', () => {
    const payload = buildClientePayload(
      {
        nomeRazao: '  Mercado Aurora Ltda  ',
        tipoDocumento: 2,
        cpfCnpj: '12345678000199',
        telefone: '6133330000',
        status: 0,
        observacoes: '  Cliente VIP  ',
        enderecos: [
          { idEndereco: 99, cep: ' 70000-000 ', logradouro: ' Rua A ', uf: 'DF' },
          { cep: '', logradouro: '' },
          { cep: '', cidade: 'Goiânia' }
        ]
      },
      { isEdit: false }
    );

    expect(payload.nomeRazao).toBe('Mercado Aurora Ltda');
    expect(payload.tipoDocumento).toBe(2);
    expect(payload.status).toBe(0);
    expect(payload.observacoes).toBe('Cliente VIP');
    expect(payload.enderecos?.length).toBe(2);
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
        tipoDocumento: 'invalido',
        status: '',
        endereco: { idEndereco: 7, cep: '71000-000', cidade: 'Brasilia' }
      },
      { isEdit: true }
    );

    expect(payload['idCliente']).toBe(42);
    expect(payload['tipoDocumento']).toBe(1);
    expect(payload['status']).toBe(1);
    expect((payload['enderecos'] as Array<Record<string, unknown>>)[0]['idEndereco']).toBe(7);

    const noId = buildClientePayload({ nomeRazao: '', enderecos: undefined }, { isEdit: true });
    expect(noId.idCliente).toBeUndefined();
    expect(noId.enderecos).toEqual([]);
  });

  it('cobre normalizeEntityPayload para products, suppliers, users, expenses, paymentMethods e menus', () => {
    const prod = normalizeEntityPayload(
      { key: 'products' },
      {
        descricao: 'Cimento',
        categoria: { idCategoria: '3' },
        fornecedor: { idFornecedor: '7' }
      }
    );
    expect(prod['quantidadeEstoque']).toBe(0);
    expect((prod['categoria'] as Record<string, unknown>)['idCategoria']).toBe(3);
    expect((prod['fornecedor'] as Record<string, unknown>)['idFornecedor']).toBe(7);

    const prodNoRelations = normalizeEntityPayload({ key: 'products' }, { descricao: 'Areia' });
    expect(prodNoRelations['valorVenda']).toBe(0);

    const sup = normalizeEntityPayload({ key: 'suppliers' }, { razaoSocial: 'Forn X' });
    expect(sup['dataCadastro']).toBeTruthy();
    const supWithDate = normalizeEntityPayload(
      { key: 'suppliers' },
      { razaoSocial: 'Forn Y', dataCadastro: '2026-01-01T00:00:00' }
    );
    expect(supWithDate['dataCadastro']).toBe('2026-01-01T00:00:00');

    const editUser = normalizeEntityPayload(
      { key: 'users' },
      { nome: 'Ana', email: 'ana@apex.local', senha: '   ', status: 0, perfil: { idPerfil: '4' } },
      { isEdit: true }
    );
    expect('senha' in editUser).toBeFalse();
    expect((editUser['perfil'] as Record<string, unknown>)['idPerfil']).toBe(4);

    const createUser = normalizeEntityPayload(
      { key: 'users' },
      { nome: 'Ana', email: 'ana@apex.local', senha: '' },
      { isEdit: false }
    );
    expect(createUser['senha']).toBe('');
    expect((createUser['perfil'] as Record<string, unknown>)['idPerfil']).toBe(1);

    const expFull = normalizeEntityPayload(
      { key: 'expenses' },
      {
        descricao: 'Luz',
        valor: '120.5',
        status: 1,
        dataPagamento: '2026-01-10',
        tipoDespesa: { idTipoDespesa: 9 },
        planoContaId: '4',
        centroCustoId: '2',
        dataVencimento: '2026-01-15',
        dataCompetencia: '',
        dataEmissao: '2026-01-01'
      }
    );
    expect(expFull['status']).toBeUndefined();
    expect(expFull['dataPagamento']).toBeUndefined();
    expect(expFull['tipoDespesaId']).toBe(9);
    expect(expFull['planoContaId']).toBe(4);
    expect(expFull['centroCustoId']).toBe(2);
    expect(expFull['dataCompetencia']).toBeUndefined();

    const expEmpty = normalizeEntityPayload({ key: 'expenses' }, { descricao: 'Agua' });
    expect(expEmpty['tipoDespesaId']).toBeUndefined();
    expect(expEmpty['planoContaId']).toBeUndefined();
    expect(expEmpty['centroCustoId']).toBeUndefined();

    const pm = normalizeEntityPayload({ key: 'paymentMethods' }, { nome: 'PIX' });
    expect(pm['tipoPagamento']).toBe(1);

    const menu = normalizeEntityPayload({ key: 'menus' }, { nome: 'Home' });
    expect(menu['exibir']).toBe(1);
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

    const formClientNoAddr = formModelFromRow({ key: 'clients' }, { idCliente: 6 });
    expect(formClientNoAddr['endereco']).toEqual({});

    const formExpense = formModelFromRow(
      { key: 'expenses' },
      { idDespesa: 9, tipoDespesa: { idTipoDespesa: 4, nome: 'Energia' } }
    );
    expect(formExpense['tipoDespesaId']).toBe(4);

    const formExpenseAlready = formModelFromRow({ key: 'expenses' }, { idDespesa: 10, tipoDespesaId: 8 });
    expect(formExpenseAlready['tipoDespesaId']).toBe(8);
  });

  it('constroi payloads especificos de fornecedor, produto, usuario e despesa', () => {
    const fornEdit = buildFornecedorPayload(
      {
        idFornecedor: 12,
        razaoSocial: ' Distribuidora Sul ',
        nomeFantasia: ' Sul ',
        cnpj: '11.222.333/0001-81',
        telefone: '1133334444',
        endereco: { cep: '***-100', uf: 'sp' }
      },
      { isEdit: true }
    );
    expect(fornEdit.idFornecedor).toBe(12);
    expect(fornEdit.cnpj).toBe('11222333000181');
    expect(fornEdit.endereco?.cep).toBe('***-100');

    const fornMasked = buildFornecedorPayload({ cnpj: '11.***.***/0001-81' });
    expect(fornMasked.cnpj).toBe('11.***.***/0001-81');
    const fornLetters = buildFornecedorPayload({ cnpj: 'SEM-CNPJ' });
    expect(fornLetters.cnpj).toBe('SEM-CNPJ');

    const prodCreate = buildProdutoPayload({
      descricao: ' Cabo 10mm ',
      categoriaId: 2,
      fornecedorId: 5,
      dataAquisicao: '2026-03-10',
      custo: -5,
      valorVenda: 15.5,
      margem: '30' as unknown as number,
      quantidadeEstoque: 10.9,
      estoqueMinimo: 2,
      icms: 18,
      ipi: '' as unknown as number,
      pis: 1.65,
      cofins: 7.6
    });
    expect(prodCreate.dataAquisicao).toBe('2026-03-10T00:00:00');
    expect(prodCreate.custo).toBe(0);
    expect(prodCreate.quantidadeEstoque).toBe(10);
    expect((prodCreate.categoria as unknown as Record<string, unknown>)['idCategoria']).toBe(2);
    expect((prodCreate.fornecedor as unknown as Record<string, unknown>)['idFornecedor']).toBe(5);
    expect(prodCreate.ipi).toBeUndefined();

    const prodFractional = buildProdutoPayload({
      descricao: 'Cabo Fracionado',
      permiteVendaFracionada: true,
      casasDecimaisQuantidade: 4,
      quantidadeEstoque: 12.375,
      estoqueMinimo: 2.5,
      valorVenda: 15.5
    });
    expect(prodFractional.permiteVendaFracionada).toBeTrue();
    expect(prodFractional.quantidadeEstoque).toBe(12.375);
    expect(prodFractional.estoqueMinimo).toBe(2.5);
    expect(prodFractional.casasDecimaisQuantidade).toBe(4);

    const prodEdit = buildProdutoPayload(
      {
        idProduto: 88,
        descricao: 'Item Edit',
        dataAquisicao: '2026-03-10T12:00:00',
        categoria: { idCategoria: 9, descricao: 'Cabos' },
        fornecedor: { idFornecedor: 4, razaoSocial: 'Forn 4', cnpj: '11222333000181' }
      },
      { isEdit: true }
    );
    expect(prodEdit.idProduto).toBe(88);
    expect(prodEdit.dataAquisicao).toBe('2026-03-10T12:00:00');

    const userEditWithPwd = buildUsuarioPayload(
      { idUsuario: 3, nome: 'Carlos', login: 'carlos', senha: '  Apex@2026 ', perfilId: 2 },
      { isEdit: true }
    );
    expect(userEditWithPwd.idUsuario).toBe(3);
    expect(userEditWithPwd.senha).toBe('Apex@2026');
    expect((userEditWithPwd.perfil as Record<string, unknown>)['idPerfil']).toBe(2);

    const userEditNoPwd = buildUsuarioPayload({ nome: 'Carlos', login: 'carlos', senha: '' }, { isEdit: true });
    expect(userEditNoPwd.senha).toBeUndefined();

    const userCreateEmpty = buildUsuarioPayload({ nome: '', login: '', perfil: { idPerfil: 5 } }, { isEdit: false });
    expect(userCreateEmpty.senha).toBe('');

    const desp = buildDespesaPayload({
      descricao: ' Frete ',
      valor: 85.4,
      tipoDespesa: { idTipoDespesa: 3, nome: 'Logistica' },
      planoContaId: 10,
      centroCustoId: 20,
      dataVencimento: '2026-04-01'
    });
    expect(desp.tipoDespesaId).toBe(3);
    expect(desp.planoContaId).toBe(10);
    expect(desp.centroCustoId).toBe(20);
    expect(desp.dataVencimento).toBe('2026-04-01');
  });

  it('cobre helpers utilitarios de normalizacao', () => {
    expect(toOptionalPositiveInt(null)).toBeUndefined();
    expect(toOptionalPositiveInt('0')).toBeUndefined();
    expect(toOptionalPositiveInt('12.9')).toBe(12);
    expect(cleanOptionalText(123)).toBe('123');
    expect(cleanOptionalText(null)).toBeUndefined();
    expect(cleanOptionalText('  ')).toBeUndefined();
    expect(resolveStatusValue('abc', 1)).toBe(1);
    expect(resolveStatusValue(0, 1)).toBe(0);
    expect(normalizeUf(123, 'rj')).toBe('RJ');
    expect(normalizeUf('', 'Distrito Federal')).toBeUndefined();
    expect(normalizeCep('')).toBe('');
    expect(normalizeCep('70.070-100')).toBe('70070100');
    expect(normalizeCep('01001-000')).toBe('01001-000');
  });
});
