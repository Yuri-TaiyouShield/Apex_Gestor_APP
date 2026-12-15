import { HttpParams } from '@angular/common/http';
import { Injectable, inject } from '@angular/core';
import { Observable, switchMap, tap } from 'rxjs';

import { Identifiable } from '../models/common.models';
import {
  AtivarContingenciaRequest,
  AtivarContingenciaResponse,
  CertificadoResumo,
  ConfiguracaoFiscalRequest,
  ConfiguracaoFiscalResponse,
  ContingenciaOutboxResponse,
  DesativarContingenciaResponse,
  EmitirNotaFiscalRequest,
  EventoCancelamentoRequest,
  EventoCartaCorrecaoRequest,
  ExportacaoContabilLote,
  IbptImportacaoResponse,
  InutilizarNumeracaoRequest,
  ModeloDocumentoFiscal,
  NfeXmlEfetivacaoRequest,
  NfeXmlPreview,
  NotaFiscalEntrada,
  NotaFiscalEventoResponse,
  NotaFiscalInutilizacao,
  NotaFiscalResponse,
  ProdutoFiscalPerfil,
  ProdutoFiscalPerfilRequest,
  ProdutoFornecedor,
  RegraTributariaFiscal,
  RegraTributariaRequest,
  RelatorioValidacaoContabil,
  StatusServicoResponse
} from '../models/fiscal.models';
import { ApiTransportService } from './api-transport.service';

const FISCAL_BASE = '/api/v1/fiscal';

@Injectable({ providedIn: 'root' })
export class FiscalApiService {
  private readonly transport = inject(ApiTransportService);

  invoiceEntry(payload: Identifiable, idempotencyKey = this.transport.newIdempotencyKey()): Observable<Identifiable> {
    return this.transport.postWithIdempotency<Identifiable>('/api/nfs/entrada', payload, idempotencyKey).pipe(
      tap(() => this.transport.invalidateOperationalSaleData())
    );
  }

  preAnalisarNfeXmlFile(file: File): Observable<NfeXmlPreview> {
    const formData = new FormData();
    formData.append('file', file, file.name);
    return this.transport.readiness.waitForApi().pipe(
      switchMap(() => this.transport.http.post<NfeXmlPreview>(this.transport.config.apiUrl('/api/nfs/xml/pre-analisar'), formData))
    );
  }

  preAnalisarNfeXmlTexto(xml: string): Observable<NfeXmlPreview> {
    return this.transport.readiness.waitForApi().pipe(
      switchMap(() => this.transport.http.post<NfeXmlPreview>(this.transport.config.apiUrl('/api/nfs/xml/pre-analisar'), { xml }))
    );
  }

  efetivarNfeXml(
    payload: NfeXmlEfetivacaoRequest,
    idempotencyKey = this.transport.newIdempotencyKey()
  ): Observable<NotaFiscalEntrada> {
    return this.transport.postWithIdempotency<NotaFiscalEntrada>('/api/nfs/xml/efetivar', payload, idempotencyKey).pipe(
      tap(() => {
        this.transport.invalidateOperationalSaleData();
        this.transport.invalidate('/api/nfs');
        this.transport.invalidate('/api/fornecedores');
      })
    );
  }

  listarNfsEntrada(refresh = false): Observable<NotaFiscalEntrada[]> {
    return this.transport.list<NotaFiscalEntrada>('/api/nfs/entrada', { refresh });
  }

  detalharNfEntrada(id: number): Observable<NotaFiscalEntrada> {
    return this.transport.getById<NotaFiscalEntrada>('/api/nfs/entrada', id);
  }

  listarDeParaFornecedor(refresh = false): Observable<ProdutoFornecedor[]> {
    return this.transport.list<ProdutoFornecedor>('/api/nfs/de-para', { refresh });
  }

  // --- Configuracao Fiscal da Filial ---

  obterConfiguracaoFiscal(): Observable<ConfiguracaoFiscalResponse> {
    return this.transport.readiness.waitForApi().pipe(
      switchMap(() =>
        this.transport.http.get<ConfiguracaoFiscalResponse>(this.transport.config.apiUrl(`${FISCAL_BASE}/configuracao`))
      )
    );
  }

  salvarConfiguracaoFiscal(payload: ConfiguracaoFiscalRequest): Observable<ConfiguracaoFiscalResponse> {
    return this.transport.readiness.waitForApi().pipe(
      switchMap(() =>
        this.transport.http.put<ConfiguracaoFiscalResponse>(this.transport.config.apiUrl(`${FISCAL_BASE}/configuracao`), payload)
      ),
      tap(() => this.transport.invalidate(FISCAL_BASE))
    );
  }

  // --- Cofre de Certificados Digitais A1 ---

  listarCertificados(): Observable<CertificadoResumo[]> {
    return this.transport.list<CertificadoResumo>(`${FISCAL_BASE}/certificados`);
  }

  buscarCertificadoAtivo(): Observable<CertificadoResumo> {
    return this.transport.readiness.waitForApi().pipe(
      switchMap(() =>
        this.transport.http.get<CertificadoResumo>(this.transport.config.apiUrl(`${FISCAL_BASE}/certificados/ativo`))
      )
    );
  }

  uploadCertificadoA1(file: File, senha: string): Observable<CertificadoResumo> {
    const formData = new FormData();
    formData.append('file', file, file.name);
    formData.append('senha', senha);
    return this.transport.readiness.waitForApi().pipe(
      switchMap(() =>
        this.transport.http.post<CertificadoResumo>(this.transport.config.apiUrl(`${FISCAL_BASE}/certificados/a1`), formData)
      ),
      tap(() => this.transport.invalidate(`${FISCAL_BASE}/certificados`))
    );
  }

  revogarCertificado(idCertificado: number): Observable<CertificadoResumo> {
    return this.transport.delete<CertificadoResumo>(`${FISCAL_BASE}/certificados/${idCertificado}`);
  }

  // --- Regras Tributarias, Perfil Fiscal de Produto e IBPT ---

  listarRegrasTributarias(refresh = false): Observable<RegraTributariaFiscal[]> {
    return this.transport.list<RegraTributariaFiscal>(`${FISCAL_BASE}/regras-tributarias`, { refresh });
  }

  criarRegraTributaria(payload: RegraTributariaRequest): Observable<RegraTributariaFiscal> {
    return this.transport.create<RegraTributariaFiscal>(`${FISCAL_BASE}/regras-tributarias`, payload);
  }

  atualizarRegraTributaria(idRegra: number, payload: RegraTributariaRequest): Observable<RegraTributariaFiscal> {
    return this.transport.update<RegraTributariaFiscal>(`${FISCAL_BASE}/regras-tributarias`, idRegra, payload);
  }

  salvarPerfilFiscalProduto(payload: ProdutoFiscalPerfilRequest): Observable<ProdutoFiscalPerfil> {
    return this.transport.readiness.waitForApi().pipe(
      switchMap(() =>
        this.transport.http.put<ProdutoFiscalPerfil>(this.transport.config.apiUrl(`${FISCAL_BASE}/produtos/perfil-fiscal`), payload)
      ),
      tap(() => this.transport.invalidate(FISCAL_BASE))
    );
  }

  importarIbpt(uf: string, file: File, versao = 'IBPT'): Observable<IbptImportacaoResponse> {
    const formData = new FormData();
    formData.append('uf', uf);
    formData.append('versao', versao);
    formData.append('file', file, file.name);
    return this.transport.readiness.waitForApi().pipe(
      switchMap(() =>
        this.transport.http.post<IbptImportacaoResponse>(this.transport.config.apiUrl(`${FISCAL_BASE}/ibpt/importar`), formData)
      )
    );
  }

  // --- Emissao, Consulta, Eventos, Inutilizacao e DANFE ---

  emitirNotaFiscal(
    payload: EmitirNotaFiscalRequest,
    idempotencyKey = this.transport.newIdempotencyKey()
  ): Observable<NotaFiscalResponse> {
    return this.transport.postWithIdempotency<NotaFiscalResponse>(`${FISCAL_BASE}/notas/emitir`, payload, idempotencyKey).pipe(
      tap(() => this.transport.invalidate(FISCAL_BASE))
    );
  }

  listarNotasFiscais(refresh = false): Observable<NotaFiscalResponse[]> {
    return this.transport.list<NotaFiscalResponse>(`${FISCAL_BASE}/notas`, { refresh });
  }

  buscarNotaFiscal(idNfSaida: number): Observable<NotaFiscalResponse> {
    return this.transport.getById<NotaFiscalResponse>(`${FISCAL_BASE}/notas`, idNfSaida);
  }

  listarEventosNota(idNfSaida: number): Observable<NotaFiscalEventoResponse[]> {
    return this.transport.readiness.waitForApi().pipe(
      switchMap(() =>
        this.transport.http.get<NotaFiscalEventoResponse[]>(
          this.transport.config.apiUrl(`${FISCAL_BASE}/notas/${idNfSaida}/eventos`)
        )
      )
    );
  }

  consultarProtocoloNota(idNfSaida: number): Observable<NotaFiscalResponse> {
    return this.transport.readiness.waitForApi().pipe(
      switchMap(() =>
        this.transport.http.post<NotaFiscalResponse>(
          this.transport.config.apiUrl(`${FISCAL_BASE}/notas/${idNfSaida}/consultar`),
          {}
        )
      ),
      tap(() => this.transport.invalidate(FISCAL_BASE))
    );
  }

  cancelarNotaFiscal(idNfSaida: number, payload: EventoCancelamentoRequest): Observable<NotaFiscalEventoResponse> {
    return this.transport.readiness.waitForApi().pipe(
      switchMap(() =>
        this.transport.http.post<NotaFiscalEventoResponse>(
          this.transport.config.apiUrl(`${FISCAL_BASE}/notas/${idNfSaida}/cancelar`),
          payload
        )
      ),
      tap(() => this.transport.invalidate(FISCAL_BASE))
    );
  }

  enviarCartaCorrecao(idNfSaida: number, payload: EventoCartaCorrecaoRequest): Observable<NotaFiscalEventoResponse> {
    return this.transport.readiness.waitForApi().pipe(
      switchMap(() =>
        this.transport.http.post<NotaFiscalEventoResponse>(
          this.transport.config.apiUrl(`${FISCAL_BASE}/notas/${idNfSaida}/carta-correcao`),
          payload
        )
      ),
      tap(() => this.transport.invalidate(FISCAL_BASE))
    );
  }

  inutilizarNumeracaoFiscal(payload: InutilizarNumeracaoRequest): Observable<NotaFiscalInutilizacao> {
    return this.transport.readiness.waitForApi().pipe(
      switchMap(() =>
        this.transport.http.post<NotaFiscalInutilizacao>(this.transport.config.apiUrl(`${FISCAL_BASE}/inutilizar`), payload)
      ),
      tap(() => this.transport.invalidate(FISCAL_BASE))
    );
  }

  downloadXml(idNfSaida: number): Observable<string> {
    return this.transport.readiness.waitForApi().pipe(
      switchMap(() =>
        this.transport.http.get(this.transport.config.apiUrl(`${FISCAL_BASE}/notas/${idNfSaida}/xml`), {
          responseType: 'text'
        })
      )
    );
  }

  downloadDanfePdf(idNfSaida: number, larguraMm?: number): Observable<Blob> {
    const params = larguraMm !== undefined
      ? new HttpParams().set('larguraMm', String(larguraMm))
      : undefined;
    return this.transport.readiness.waitForApi().pipe(
      switchMap(() =>
        this.transport.http.get(this.transport.config.apiUrl(`${FISCAL_BASE}/notas/${idNfSaida}/danfe`), {
          params,
          responseType: 'blob'
        })
      )
    );
  }

  downloadDanfeEscPos(idNfSaida: number): Observable<Blob> {
    return this.transport.readiness.waitForApi().pipe(
      switchMap(() =>
        this.transport.http.get(this.transport.config.apiUrl(`${FISCAL_BASE}/notas/${idNfSaida}/escpos`), {
          responseType: 'blob'
        })
      )
    );
  }

  // --- Status SEFAZ e Contingencia ---

  consultarStatusSefaz(modelo: ModeloDocumentoFiscal = '55'): Observable<StatusServicoResponse> {
    const params = new HttpParams().set('modelo', modelo);
    return this.transport.getWithOptionalParams<StatusServicoResponse>(`${FISCAL_BASE}/sefaz/status`, params);
  }

  listarOutboxContingencia(refresh = false): Observable<ContingenciaOutboxResponse[]> {
    return this.transport.list<ContingenciaOutboxResponse>(`${FISCAL_BASE}/contingencia/outbox`, { refresh });
  }

  ativarContingencia(payload: AtivarContingenciaRequest): Observable<AtivarContingenciaResponse> {
    return this.transport.readiness.waitForApi().pipe(
      switchMap(() =>
        this.transport.http.post<AtivarContingenciaResponse>(
          this.transport.config.apiUrl(`${FISCAL_BASE}/contingencia/ativar`),
          payload
        )
      ),
      tap(() => this.transport.invalidate(FISCAL_BASE))
    );
  }

  desativarContingencia(): Observable<DesativarContingenciaResponse> {
    return this.transport.readiness.waitForApi().pipe(
      switchMap(() =>
        this.transport.http.post<DesativarContingenciaResponse>(
          this.transport.config.apiUrl(`${FISCAL_BASE}/contingencia/desativar`),
          {}
        )
      ),
      tap(() => this.transport.invalidate(FISCAL_BASE))
    );
  }

  reenviarNotaContingencia(idNfSaida: number): Observable<ContingenciaOutboxResponse> {
    return this.transport.readiness.waitForApi().pipe(
      switchMap(() =>
        this.transport.http.post<ContingenciaOutboxResponse>(
          this.transport.config.apiUrl(`${FISCAL_BASE}/contingencia/outbox/${idNfSaida}/reenviar`),
          {}
        )
      ),
      tap(() => this.transport.invalidate(FISCAL_BASE))
    );
  }

  // --- SPED, Sintegra e Portal do Contador ---

  validarCompetenciaFiscal(competencia: string): Observable<RelatorioValidacaoContabil> {
    const params = new HttpParams().set('competencia', competencia);
    return this.transport.getWithOptionalParams<RelatorioValidacaoContabil>(`${FISCAL_BASE}/obrigacoes/validar`, params);
  }

  exportarSpedIcmsIpi(competencia: string): Observable<Blob> {
    return this.downloadCompetenciaBlob(`${FISCAL_BASE}/obrigacoes/sped-efd-icms-ipi`, competencia);
  }

  exportarSpedContribuicoes(competencia: string): Observable<Blob> {
    return this.downloadCompetenciaBlob(`${FISCAL_BASE}/obrigacoes/sped-efd-contribuicoes`, competencia);
  }

  exportarSintegra(competencia: string): Observable<Blob> {
    return this.downloadCompetenciaBlob(`${FISCAL_BASE}/obrigacoes/sintegra`, competencia);
  }

  exportarPacoteContador(competencia: string): Observable<Blob> {
    return this.downloadCompetenciaBlob(`${FISCAL_BASE}/portal-contador/pacote`, competencia);
  }

  listarLotesExportacao(refresh = false): Observable<ExportacaoContabilLote[]> {
    return this.transport.list<ExportacaoContabilLote>(`${FISCAL_BASE}/obrigacoes/lotes`, { refresh });
  }

  private downloadCompetenciaBlob(path: string, competencia: string): Observable<Blob> {
    const params = new HttpParams().set('competencia', competencia);
    return this.transport.readiness.waitForApi().pipe(
      switchMap(() =>
        this.transport.http.get(this.transport.config.apiUrl(path), {
          params,
          responseType: 'blob'
        })
      )
    );
  }
}
