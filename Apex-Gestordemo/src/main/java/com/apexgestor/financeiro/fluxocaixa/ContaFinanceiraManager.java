package com.apexgestor.financeiro.fluxocaixa;

import DTO.ContaFinanceiraRequestDTO;
import DTO.ContaFinanceiraResponseDTO;
import Model.ContaFinanceira;
import Model.TipoContaFinanceira;
import Repository.ContaFinanceiraRepository;
import jakarta.persistence.EntityNotFoundException;
import jakarta.servlet.http.HttpServletRequest;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import org.springframework.stereotype.Component;

/**
 * Gerenciamento do cadastro e bootstrap idempotente de Contas Financeiras (caixa, bancos, adquirentes).
 */
@Component
public class ContaFinanceiraManager {

    private final ContaFinanceiraRepository contaFinanceiraRepository;
    private final FluxoCaixaSupport support;

    public ContaFinanceiraManager(
            ContaFinanceiraRepository contaFinanceiraRepository,
            FluxoCaixaSupport support) {
        this.contaFinanceiraRepository = contaFinanceiraRepository;
        this.support = support;
    }

    public List<ContaFinanceiraResponseDTO> inicializarContasPadrao(
            Long empresaId,
            Long filialId,
            HttpServletRequest request) {
        support.requireTenant(empresaId, filialId);
        garantirContasePadraoInterno(empresaId, filialId);
        List<ContaFinanceiraResponseDTO> lista = listarContas(true, false, empresaId, filialId);
        support.registrarAuditoria("CONTAS_FINANCEIRAS_BOOTSTRAP", "ContaFinanceira", null,
                "contas=" + lista.size(), "Inicializacao idempotente de contas financeiras padrao.",
                empresaId, filialId, request);
        return lista;
    }

    public List<ContaFinanceiraResponseDTO> listarContas(
            Boolean somenteAtivas,
            Boolean consolidarFiliais,
            Long empresaId,
            Long filialId) {
        support.requireTenant(empresaId, filialId);
        Map<Long, String> nomesFiliais = support.mapaNomesFiliais(empresaId, filialId);
        List<ContaFinanceira> contas;
        if (Boolean.TRUE.equals(consolidarFiliais)) {
            contas = contaFinanceiraRepository.findByEmpresaIdAndAtivoTrueOrderByFilialIdAscPadraoDescNomeAsc(empresaId);
        } else if (Boolean.TRUE.equals(somenteAtivas)) {
            contas = contaFinanceiraRepository.findByEmpresaIdAndFilialIdAndAtivoTrueOrderByPadraoDescNomeAsc(empresaId, filialId);
        } else {
            contas = contaFinanceiraRepository.findByEmpresaIdAndFilialIdOrderByPadraoDescNomeAsc(empresaId, filialId);
        }
        return contas.stream()
                .map(c -> support.toContaResponse(c, nomesFiliais.getOrDefault(c.getFilialId(), "Filial #" + c.getFilialId())))
                .toList();
    }

    public ContaFinanceiraResponseDTO criarConta(
            ContaFinanceiraRequestDTO body,
            Long empresaId,
            Long filialId,
            HttpServletRequest request) {
        support.requireTenant(empresaId, filialId);
        String codigo = support.normalizeRequired(body.codigo(), "Codigo da conta financeira e obrigatorio.").toUpperCase(Locale.ROOT);
        String nome = support.normalizeRequired(body.nome(), "Nome da conta financeira e obrigatorio.");
        if (body.tipoConta() == null) {
            throw new IllegalArgumentException("Tipo da conta financeira e obrigatorio.");
        }
        contaFinanceiraRepository.findByCodigoAndEmpresaIdAndFilialId(codigo, empresaId, filialId)
                .ifPresent(existing -> {
                    throw new IllegalArgumentException("Ja existe conta financeira com o codigo " + codigo + " nesta filial.");
                });

        BigDecimal saldoIni = support.scale2(body.saldoInicial());
        ContaFinanceira conta = new ContaFinanceira();
        conta.setEmpresaId(empresaId);
        conta.setFilialId(filialId);
        conta.setCodigo(codigo);
        conta.setNome(nome);
        conta.setTipoConta(body.tipoConta());
        conta.setBancoCodigo(support.trimToNull(body.bancoCodigo()));
        conta.setBancoNome(support.trimToNull(body.bancoNome()));
        conta.setAgencia(support.trimToNull(body.agencia()));
        conta.setNumeroConta(support.trimToNull(body.numeroConta()));
        conta.setSaldoInicial(saldoIni);
        conta.setSaldoAtual(saldoIni);
        conta.setDataSaldoInicial(body.dataSaldoInicial() != null ? body.dataSaldoInicial() : LocalDate.now());
        conta.setPadrao(Boolean.TRUE.equals(body.padrao()));
        conta.setAtivo(body.ativo() == null || body.ativo());
        conta.setCriadoEm(LocalDateTime.now());

        if (conta.isPadrao()) {
            desmarcarOutrasPadrao(empresaId, filialId, null);
        }

        ContaFinanceira salva = contaFinanceiraRepository.save(conta);
        support.registrarAuditoria("CONTA_FINANCEIRA_CRIADA", "ContaFinanceira", salva.getIdContaFinanceira(),
                "codigo=" + salva.getCodigo() + ";saldoInicial=" + salva.getSaldoInicial(),
                "Criacao de conta financeira/bancaria.", empresaId, filialId, request);
        Map<Long, String> nomesFiliais = support.mapaNomesFiliais(empresaId, filialId);
        return support.toContaResponse(salva, nomesFiliais.getOrDefault(filialId, "Filial #" + filialId));
    }

    public ContaFinanceiraResponseDTO atualizarConta(
            Long id,
            ContaFinanceiraRequestDTO body,
            Long empresaId,
            Long filialId,
            HttpServletRequest request) {
        support.requireTenant(empresaId, filialId);
        ContaFinanceira existente = contaFinanceiraRepository
                .findByIdContaFinanceiraAndEmpresaIdAndFilialId(id, empresaId, filialId)
                .orElseThrow(() -> new EntityNotFoundException("Conta financeira nao encontrada no tenant."));

        String codigo = support.normalizeRequired(body.codigo(), "Codigo da conta financeira e obrigatorio.").toUpperCase(Locale.ROOT);
        String nome = support.normalizeRequired(body.nome(), "Nome da conta financeira e obrigatorio.");
        contaFinanceiraRepository.findByCodigoAndEmpresaIdAndFilialId(codigo, empresaId, filialId)
                .ifPresent(other -> {
                    if (!Objects.equals(other.getIdContaFinanceira(), id)) {
                        throw new IllegalArgumentException("Ja existe outra conta financeira com o codigo " + codigo + ".");
                    }
                });

        BigDecimal diffSaldoIni = body.saldoInicial() != null
                ? support.scale2(body.saldoInicial()).subtract(support.nvl(existente.getSaldoInicial()))
                : BigDecimal.ZERO;

        existente.setCodigo(codigo);
        existente.setNome(nome);
        if (body.tipoConta() != null) {
            existente.setTipoConta(body.tipoConta());
        }
        existente.setBancoCodigo(support.trimToNull(body.bancoCodigo()));
        existente.setBancoNome(support.trimToNull(body.bancoNome()));
        existente.setAgencia(support.trimToNull(body.agencia()));
        existente.setNumeroConta(support.trimToNull(body.numeroConta()));
        if (body.saldoInicial() != null) {
            existente.setSaldoInicial(support.scale2(body.saldoInicial()));
            existente.setSaldoAtual(support.scale2(support.nvl(existente.getSaldoAtual()).add(diffSaldoIni)));
        }
        if (body.dataSaldoInicial() != null) {
            existente.setDataSaldoInicial(body.dataSaldoInicial());
        }
        if (body.padrao() != null) {
            existente.setPadrao(body.padrao());
            if (body.padrao()) {
                desmarcarOutrasPadrao(empresaId, filialId, id);
            }
        }
        if (body.ativo() != null) {
            existente.setAtivo(body.ativo());
        }
        existente.setAtualizadoEm(LocalDateTime.now());

        ContaFinanceira salva = contaFinanceiraRepository.save(existente);
        support.registrarAuditoria("CONTA_FINANCEIRA_ATUALIZADA", "ContaFinanceira", salva.getIdContaFinanceira(),
                "codigo=" + salva.getCodigo() + ";saldoAtual=" + salva.getSaldoAtual(),
                "Atualizacao de conta financeira/bancaria.", empresaId, filialId, request);
        Map<Long, String> nomesFiliais = support.mapaNomesFiliais(empresaId, filialId);
        return support.toContaResponse(salva, nomesFiliais.getOrDefault(filialId, "Filial #" + filialId));
    }

    public ContaFinanceira resolverContaFinanceiraOperacao(Long contaId, Long empresaId, Long filialId) {
        if (contaId != null) {
            return contaFinanceiraRepository.findByIdContaFinanceiraAndEmpresaIdAndFilialId(contaId, empresaId, filialId)
                    .orElseThrow(() -> new EntityNotFoundException("Conta financeira nao encontrada no tenant."));
        }
        garantirContasePadraoInterno(empresaId, filialId);
        return contaFinanceiraRepository
                .findFirstByEmpresaIdAndFilialIdAndPadraoTrueAndAtivoTrueOrderByIdContaFinanceiraAsc(empresaId, filialId)
                .or(() -> contaFinanceiraRepository
                        .findByEmpresaIdAndFilialIdAndAtivoTrueOrderByPadraoDescNomeAsc(empresaId, filialId)
                        .stream()
                        .findFirst())
                .orElseThrow(() -> new IllegalStateException("Nenhuma conta financeira ativa disponivel na filial."));
    }

    public void garantirContasePadraoInterno(Long empresaId, Long filialId) {
        List<ContaFinanceira> atuais = contaFinanceiraRepository.findByEmpresaIdAndFilialIdOrderByPadraoDescNomeAsc(empresaId, filialId);
        if (!atuais.isEmpty()) {
            return;
        }
        LocalDate hoje = LocalDate.now();
        salvarContaSeed(empresaId, filialId, "CX-LOJA", "Caixa Fisico Loja", TipoContaFinanceira.CAIXA_FISICO, null, null, hoje, true);
        salvarContaSeed(empresaId, filialId, "BC-PRINCIPAL", "Conta Bancaria Principal", TipoContaFinanceira.CONTA_CORRENTE, "001", "Banco Principal", hoje, false);
        salvarContaSeed(empresaId, filialId, "OP-CARTAO", "Adquirente / Operadora de Cartoes", TipoContaFinanceira.OPERADORA_CARTAO, null, "Operadora Cartoes", hoje, false);
    }

    private ContaFinanceira salvarContaSeed(
            Long empresaId,
            Long filialId,
            String codigo,
            String nome,
            TipoContaFinanceira tipo,
            String bancoCod,
            String bancoNome,
            LocalDate dataIni,
            boolean padrao) {
        ContaFinanceira c = new ContaFinanceira();
        c.setEmpresaId(empresaId);
        c.setFilialId(filialId);
        c.setCodigo(codigo);
        c.setNome(nome);
        c.setTipoConta(tipo);
        c.setBancoCodigo(bancoCod);
        c.setBancoNome(bancoNome);
        c.setSaldoInicial(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
        c.setSaldoAtual(BigDecimal.ZERO.setScale(2, RoundingMode.HALF_UP));
        c.setDataSaldoInicial(dataIni);
        c.setPadrao(padrao);
        c.setAtivo(true);
        c.setCriadoEm(LocalDateTime.now());
        return contaFinanceiraRepository.save(c);
    }

    private void desmarcarOutrasPadrao(Long empresaId, Long filialId, Long excetoId) {
        for (ContaFinanceira c : contaFinanceiraRepository.findByEmpresaIdAndFilialIdOrderByPadraoDescNomeAsc(empresaId, filialId)) {
            if (c.isPadrao() && !Objects.equals(c.getIdContaFinanceira(), excetoId)) {
                c.setPadrao(false);
                contaFinanceiraRepository.save(c);
            }
        }
    }
}
