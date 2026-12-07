package Service;

import DTO.CaixaAbrirSessaoRequestDTO;
import DTO.CaixaFecharSessaoRequestDTO;
import DTO.CaixaFormaPagamentoResumoDTO;
import DTO.CaixaMovimentacaoResponseDTO;
import DTO.CaixaOperacaoAbrirRequestDTO;
import DTO.CaixaOperacaoConferenciaResponseDTO;
import DTO.CaixaOperacaoFecharRequestDTO;
import DTO.CaixaSessaoResponseDTO;
import DTO.CaixaTerminalRequestDTO;
import DTO.CaixaTerminalResponseDTO;
import Model.CaixaMovimentacao;
import Model.CaixaOperacaoFilial;
import Model.CaixaOperacaoStatus;
import Model.CaixaSessao;
import Model.CaixaStatus;
import Model.CaixaTerminal;
import Model.Filial;
import Model.Usuario;
import Repository.CaixaMovimentacaoRepository;
import Repository.CaixaOperacaoFilialRepository;
import Repository.CaixaSessaoRepository;
import Repository.CaixaTerminalRepository;
import Repository.FilialRepository;
import Repository.UsuarioRepository;
import Repository.VendaPagamentoRepository;
import com.Apex.Apex_Gestordemo.security.ApexPermission;
import jakarta.servlet.http.HttpServletRequest;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Isolation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
public class CaixaService {

    private CaixaSessaoRepository caixaSessaoRepository;
    private CaixaMovimentacaoRepository caixaMovimentacaoRepository;
    private PrivacyGuardService privacyGuardService;
    private AuditTrailService auditTrailService;
    private VendaPagamentoRepository vendaPagamentoRepository;
    private CaixaOperacaoFilialRepository caixaOperacaoFilialRepository;
    private CaixaTerminalRepository caixaTerminalRepository;
    private FilialRepository filialRepository;
    private UsuarioRepository usuarioRepository;
    private AuthorizationService authorizationService;

    public CaixaService() {
    }

    @Autowired
    public CaixaService(
            CaixaSessaoRepository caixaSessaoRepository,
            CaixaMovimentacaoRepository caixaMovimentacaoRepository,
            PrivacyGuardService privacyGuardService,
            AuditTrailService auditTrailService,
            VendaPagamentoRepository vendaPagamentoRepository,
            ObjectProvider<CaixaOperacaoFilialRepository> caixaOperacaoFilialProvider,
            ObjectProvider<CaixaTerminalRepository> caixaTerminalProvider,
            ObjectProvider<FilialRepository> filialRepositoryProvider,
            ObjectProvider<UsuarioRepository> usuarioRepositoryProvider,
            ObjectProvider<AuthorizationService> authorizationServiceProvider) {
        this.caixaSessaoRepository = caixaSessaoRepository;
        this.caixaMovimentacaoRepository = caixaMovimentacaoRepository;
        this.privacyGuardService = privacyGuardService;
        this.auditTrailService = auditTrailService;
        this.vendaPagamentoRepository = vendaPagamentoRepository;
        this.caixaOperacaoFilialRepository = caixaOperacaoFilialProvider == null ? null : caixaOperacaoFilialProvider.getIfAvailable();
        this.caixaTerminalRepository = caixaTerminalProvider == null ? null : caixaTerminalProvider.getIfAvailable();
        this.filialRepository = filialRepositoryProvider == null ? null : filialRepositoryProvider.getIfAvailable();
        this.usuarioRepository = usuarioRepositoryProvider == null ? null : usuarioRepositoryProvider.getIfAvailable();
        this.authorizationService = authorizationServiceProvider == null ? null : authorizationServiceProvider.getIfAvailable();
    }

    @Transactional(readOnly = true)
    public CaixaSessaoResponseDTO statusAtual(HttpServletRequest request) {
        return caixaSessaoRepository
                .findTopByOperadorLoginAndEmpresaIdAndFilialIdAndStatusOrderByAbertoEmDesc(
                        privacyGuardService.currentUserLogin(request),
                        empresaId(request),
                        filialId(request),
                        CaixaStatus.ABERTO)
                .map(this::toResponse)
                .orElse(null);
    }

    public Optional<CaixaSessao> caixaAberto(HttpServletRequest request) {
        return caixaSessaoRepository.findFirstByOperadorLoginAndEmpresaIdAndFilialIdAndStatusOrderByAbertoEmDesc(
                privacyGuardService.currentUserLogin(request),
                empresaId(request),
                filialId(request),
                CaixaStatus.ABERTO);
    }

    @Transactional(readOnly = true)
    public CaixaOperacaoConferenciaResponseDTO operacaoAtual(HttpServletRequest request) {
        if (caixaOperacaoFilialRepository == null) {
            return null;
        }
        return caixaOperacaoFilialRepository
                .findTopByEmpresaIdAndFilialIdAndStatusOrderByAbertoEmDesc(
                        empresaId(request), filialId(request), CaixaOperacaoStatus.ABERTA)
                .map(this::toOperacaoConferencia)
                .orElse(null);
    }

    @Transactional(readOnly = true)
    public CaixaOperacaoConferenciaResponseDTO conferenciaOperacao(Long operacaoId, HttpServletRequest request) {
        if (caixaOperacaoFilialRepository == null) {
            throw new IllegalStateException("Repositorio de operacao de caixa indisponivel.");
        }
        CaixaOperacaoFilial op = caixaOperacaoFilialRepository
                .findTopByIdCaixaOperacaoAndEmpresaIdAndFilialId(operacaoId, empresaId(request), filialId(request))
                .orElseThrow(() -> new IllegalArgumentException("Operacao de caixa nao encontrada na filial."));
        return toOperacaoConferencia(op);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public CaixaOperacaoConferenciaResponseDTO abrirOperacaoFilial(
            CaixaOperacaoAbrirRequestDTO body, HttpServletRequest request) {
        Long empId = empresaId(request);
        Long filId = filialId(request);
        String ator = privacyGuardService.currentUserLogin(request);
        caixaOperacaoFilialRepository
                .findFirstByEmpresaIdAndFilialIdAndStatusOrderByAbertoEmDesc(empId, filId, CaixaOperacaoStatus.ABERTA)
                .ifPresent(existing -> {
                    throw new ResponseStatusException(HttpStatus.CONFLICT,
                            "Ja existe operacao geral de caixa aberta para esta filial.");
                });
        String cnpj = filialRepository == null ? null
                : filialRepository.findByIdFilialAndEmpresaIdEmpresa(filId, empId).map(Filial::getCnpj).orElse(null);

        CaixaOperacaoFilial op = new CaixaOperacaoFilial();
        op.setEmpresaId(empId);
        op.setFilialId(filId);
        op.setFilialCnpj(cnpj);
        op.setOperacaoAbertaUnica(1);
        op.setStatus(CaixaOperacaoStatus.ABERTA);
        op.setAbertoPor(ator);
        op.setAbertoEm(LocalDateTime.now());
        op.setObservacao(body == null ? null : trimOrNull(body.observacao()));
        CaixaOperacaoFilial salva;
        try {
            salva = caixaOperacaoFilialRepository.save(op);
            caixaOperacaoFilialRepository.flush();
        } catch (DataIntegrityViolationException ex) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Ja existe operacao geral de caixa aberta para esta filial.", ex);
        }

        if (auditTrailService != null) {
            auditTrailService.registrarPrivacidade("CAIXA_OPERACAO_FILIAL_ABERTA", "CaixaOperacaoFilial",
                    salva.getIdCaixaOperacao(), "Caixa", null,
                    "filial=" + filId + ";cnpj=" + cnpj + ";abertoPor=" + ator,
                    request, "Abertura administrativa da operacao geral de caixa da filial.");
        }
        return toOperacaoConferencia(salva);
    }

    @Transactional
    public CaixaOperacaoConferenciaResponseDTO fecharOperacaoFilial(
            Long operacaoId, CaixaOperacaoFecharRequestDTO body, HttpServletRequest request) {
        Long empId = empresaId(request);
        Long filId = filialId(request);
        String ator = privacyGuardService.currentUserLogin(request);

        CaixaOperacaoFilial op = caixaOperacaoFilialRepository
                .findByIdCaixaOperacaoAndEmpresaIdAndFilialId(operacaoId, empId, filId)
                .orElseThrow(() -> new IllegalArgumentException("Operacao de caixa nao encontrada na filial."));
        if (op.getStatus() == CaixaOperacaoStatus.FECHADA) {
            throw new IllegalStateException("Operacao de caixa ja foi encerrada.");
        }
        if (body == null || !Boolean.TRUE.equals(body.conferenciaConfirmada())) {
            throw new IllegalArgumentException(
                    "Confirmacao manual de conferencia e obrigatoria para encerrar a operacao.");
        }

        List<CaixaSessao> sessoes = caixaSessaoRepository
                .findByOperacaoFilialIdAndEmpresaIdAndFilialIdOrderByAbertoEmDesc(operacaoId, empId, filId);
        List<CaixaSessao> abertas = sessoes.stream().filter(s -> s.getStatus() == CaixaStatus.ABERTO).toList();
        boolean excecaoAdmin = Boolean.TRUE.equals(body.excecaoAdministrativa());
        String justificativa = trimOrNull(body.justificativaFechamento());

        if (!abertas.isEmpty()) {
            boolean podeExcecao = authorizationService != null && authorizationService.isOwnerOrSysadmin(request);
            if (!excecaoAdmin || !podeExcecao) {
                String pendentes = abertas.stream()
                        .map(s -> (s.getTerminalNome() != null ? s.getTerminalNome() : "Caixa #" + s.getIdCaixaSessao())
                                + " (" + s.getOperadorLogin() + ")")
                        .reduce((a, b) -> a + ", " + b)
                        .orElse("");
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "Existem caixas individuais ainda abertos pendentes de conferencia/fechamento: " + pendentes);
            }
            if (justificativa == null || justificativa.length() < 15) {
                throw new IllegalArgumentException(
                        "Excecao administrativa para fechar operacao com caixas abertos exige justificativa detalhada (minimo 15 caracteres).");
            }
            for (CaixaSessao s : abertas) {
                s.setStatus(CaixaStatus.FECHADO);
                s.setCaixaAbertoUnico(null);
                BigDecimal esperado = saldoAtual(s);
                s.setSaldoFinal(esperado);
                s.setSaldoInformado(esperado);
                s.setDiferencaFechamento(BigDecimal.ZERO);
                s.setFechadoPor(ator);
                s.setFechadoEm(LocalDateTime.now());
                s.setConferenciaConfirmada(false);
                s.setJustificativaFechamento("EXCECAO_ADMIN: " + justificativa);
                caixaSessaoRepository.save(s);
            }
        }

        CaixaOperacaoConferenciaResponseDTO resumo = toOperacaoConferencia(op);
        BigDecimal esperadoDinheiro = resumo.totalEsperadoDinheiro();
        BigDecimal esperadoPix = resumo.totalEsperadoPix();
        BigDecimal esperadoCartao = resumo.totalEsperadoCartao();
        BigDecimal esperadoOutros = resumo.totalEsperadoOutros();

        BigDecimal confDinheiro = body.totalConferidoDinheiro() != null ? nonNegative(body.totalConferidoDinheiro()) : esperadoDinheiro;
        BigDecimal confPix = body.totalConferidoPix() != null ? nonNegative(body.totalConferidoPix()) : esperadoPix;
        BigDecimal confCartao = body.totalConferidoCartao() != null ? nonNegative(body.totalConferidoCartao()) : esperadoCartao;
        BigDecimal confOutros = body.totalConferidoOutros() != null ? nonNegative(body.totalConferidoOutros()) : esperadoOutros;

        BigDecimal esperadoTotal = esperadoDinheiro.add(esperadoPix).add(esperadoCartao).add(esperadoOutros);
        BigDecimal conferidoTotal = confDinheiro.add(confPix).add(confCartao).add(confOutros);
        BigDecimal diferenca = conferidoTotal.subtract(esperadoTotal).setScale(2, RoundingMode.HALF_UP);

        if (diferenca.signum() != 0 && (justificativa == null || justificativa.length() < 5)) {
            throw new IllegalArgumentException(
                    "Fechamento com diferenca de conferencia (" + diferenca + ") exige justificativa.");
        }

        op.setTotalEsperadoDinheiro(esperadoDinheiro);
        op.setTotalEsperadoPix(esperadoPix);
        op.setTotalEsperadoCartao(esperadoCartao);
        op.setTotalEsperadoOutros(esperadoOutros);
        op.setTotalConferidoDinheiro(confDinheiro);
        op.setTotalConferidoPix(confPix);
        op.setTotalConferidoCartao(confCartao);
        op.setTotalConferidoOutros(confOutros);
        op.setTotalDiferenca(diferenca);
        op.setConferenciaConfirmada(true);
        op.setJustificativaFechamento(justificativa);
        op.setStatus(CaixaOperacaoStatus.FECHADA);
        op.setOperacaoAbertaUnica(null);
        op.setFechadoPor(ator);
        op.setFechadoEm(LocalDateTime.now());
        CaixaOperacaoFilial salva = caixaOperacaoFilialRepository.save(op);

        if (auditTrailService != null) {
            auditTrailService.registrarPrivacidade("CAIXA_OPERACAO_FILIAL_FECHADA", "CaixaOperacaoFilial",
                    salva.getIdCaixaOperacao(), "Caixa", null,
                    "fechadoPor=" + ator + ";diferenca=" + diferenca + ";excecao=" + excecaoAdmin,
                    request, "Encerramento manual da operacao geral de caixa da filial.");
        }
        return toOperacaoConferencia(salva);
    }

    @Transactional(readOnly = true)
    public List<CaixaTerminalResponseDTO> listarTerminais(HttpServletRequest request) {
        if (caixaTerminalRepository == null) {
            return List.of();
        }
        Long empId = empresaId(request);
        Long filId = filialId(request);
        return caixaTerminalRepository.findByEmpresaIdAndFilialIdOrderByCodigoAsc(empId, filId).stream()
                .map(t -> {
                    Optional<CaixaSessao> aberta = caixaSessaoRepository
                            .findFirstByTerminalIdAndEmpresaIdAndFilialIdAndStatus(
                                    t.getIdCaixaTerminal(), empId, filId, CaixaStatus.ABERTO);
                    return new CaixaTerminalResponseDTO(
                            t.getIdCaixaTerminal(),
                            t.getEmpresaId(),
                            t.getFilialId(),
                            t.getCodigo(),
                            t.getNome(),
                            t.getStatus(),
                            t.getCriadoEm(),
                            aberta.isPresent(),
                            aberta.map(CaixaSessao::getOperadorLogin).orElse(null));
                })
                .toList();
    }

    @Transactional
    public CaixaTerminalResponseDTO criarTerminal(CaixaTerminalRequestDTO body, HttpServletRequest request) {
        Long empId = empresaId(request);
        Long filId = filialId(request);
        String codigo = body.codigo().trim().toUpperCase(Locale.ROOT);
        if (caixaTerminalRepository.findByCodigoAndEmpresaIdAndFilialId(codigo, empId, filId).isPresent()) {
            throw new IllegalArgumentException("Ja existe terminal cadastrado com o codigo " + codigo + " nesta filial.");
        }
        CaixaTerminal terminal = new CaixaTerminal();
        terminal.setEmpresaId(empId);
        terminal.setFilialId(filId);
        terminal.setCodigo(codigo);
        terminal.setNome(body.nome().trim());
        terminal.setStatus(1);
        CaixaTerminal salvo = caixaTerminalRepository.save(terminal);
        if (auditTrailService != null) {
            auditTrailService.registrarPrivacidade("CAIXA_TERMINAL_CRIADO", "CaixaTerminal",
                    salvo.getIdCaixaTerminal(), "Caixa", null,
                    "codigo=" + salvo.getCodigo() + ";nome=" + salvo.getNome(),
                    request, "Terminal de caixa cadastrado na filial.");
        }
        return new CaixaTerminalResponseDTO(
                salvo.getIdCaixaTerminal(), empId, filId, salvo.getCodigo(), salvo.getNome(),
                salvo.getStatus(), salvo.getCriadoEm(), false, null);
    }

    @Transactional(readOnly = true)
    public List<CaixaSessaoResponseDTO> sessoesAbertas(HttpServletRequest request) {
        return caixaSessaoRepository
                .findByEmpresaIdAndFilialIdAndStatusOrderByAbertoEmDesc(
                        empresaId(request), filialId(request), CaixaStatus.ABERTO)
                .stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<CaixaSessaoResponseDTO> historico(HttpServletRequest request) {
        boolean caixaPuro = privacyGuardService.currentRoles(request).contains("ROLE_CAIXA");
        String login = privacyGuardService.currentUserLogin(request);
        return caixaSessaoRepository.findTop20ByEmpresaIdAndFilialIdOrderByAbertoEmDesc(empresaId(request), filialId(request))
                .stream()
                .filter(c -> !caixaPuro || login.equals(c.getOperadorLogin()))
                .map(this::toResponse)
                .toList();
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public CaixaSessaoResponseDTO abrir(BigDecimal saldoInicial, HttpServletRequest request) {
        return abrir(new CaixaAbrirSessaoRequestDTO(saldoInicial, BigDecimal.ZERO, null, null, null), request);
    }

    @Transactional(isolation = Isolation.READ_COMMITTED)
    public CaixaSessaoResponseDTO abrir(CaixaAbrirSessaoRequestDTO body, HttpServletRequest request) {
        Long empId = empresaId(request);
        Long filId = filialId(request);
        String gerenteLogin = privacyGuardService.currentUserLogin(request);

        CaixaOperacaoFilial operacao = null;
        if (caixaOperacaoFilialRepository != null) {
            operacao = caixaOperacaoFilialRepository
                    .findFirstByEmpresaIdAndFilialIdAndStatusOrderByAbertoEmDesc(empId, filId, CaixaOperacaoStatus.ABERTA)
                    .orElseThrow(() -> new IllegalStateException(
                            "Inicie a operacao geral de caixa da filial antes de abrir um caixa individual."));
        }

        String operadorAlvo = trimOrNull(body == null ? null : body.operadorLogin());
        if (operadorAlvo == null) {
            operadorAlvo = gerenteLogin;
        } else {
            operadorAlvo = operadorAlvo.toLowerCase(Locale.ROOT);
            if (usuarioRepository != null) {
                Usuario operador = usuarioRepository.findByLogin(operadorAlvo)
                        .orElseThrow(() -> new IllegalArgumentException("Operador designado nao encontrado."));
                if (operador.getStatus() == 0
                        || !Objects.equals(operador.getEmpresaId(), empId)
                        || !Objects.equals(operador.getFilialId(), filId)) {
                    throw new AccessDeniedException(
                            "Operador designado nao pertence a empresa/filial ativa ou esta inativo.");
                }
            }
        }

        caixaSessaoRepository.findFirstByOperadorLoginAndEmpresaIdAndFilialIdAndStatusOrderByAbertoEmDesc(
                operadorAlvo, empId, filId, CaixaStatus.ABERTO).ifPresent(open -> {
            throw new IllegalArgumentException("Ja existe caixa aberto para este operador nesta filial.");
        });

        CaixaTerminal terminal = null;
        if (body != null && body.terminalId() != null && caixaTerminalRepository != null) {
            terminal = caixaTerminalRepository
                    .findByIdCaixaTerminalAndEmpresaIdAndFilialId(body.terminalId(), empId, filId)
                    .orElseThrow(() -> new IllegalArgumentException(
                            "Terminal de caixa nao encontrado nesta filial."));
            if (terminal.getStatus() == 0) {
                throw new IllegalArgumentException("Terminal de caixa inativo.");
            }
            caixaSessaoRepository.findFirstByTerminalIdAndEmpresaIdAndFilialIdAndStatus(
                    terminal.getIdCaixaTerminal(), empId, filId, CaixaStatus.ABERTO).ifPresent(open -> {
                throw new ResponseStatusException(HttpStatus.CONFLICT,
                        "Este terminal ja possui um caixa aberto em operacao.");
            });
        }

        BigDecimal saldoInicial = nonNegative(body == null ? null : body.valor());
        BigDecimal trocoInicial = body != null && body.valorTrocoInicial() != null
                ? nonNegative(body.valorTrocoInicial())
                : saldoInicial;

        CaixaSessao caixa = new CaixaSessao();
        caixa.setOperadorLogin(operadorAlvo);
        caixa.setAbertoPor(gerenteLogin);
        caixa.setEmpresaId(empId);
        caixa.setFilialId(filId);
        caixa.setOperacaoFilialId(operacao == null ? null : operacao.getIdCaixaOperacao());
        caixa.setTerminalId(terminal == null ? null : terminal.getIdCaixaTerminal());
        caixa.setTerminalNome(terminal == null ? null : terminal.getNome());
        caixa.setCaixaAbertoUnico(1);
        caixa.setStatus(CaixaStatus.ABERTO);
        caixa.setSaldoInicial(saldoInicial);
        caixa.setValorTrocoInicial(trocoInicial);
        caixa.setTotalVendas(BigDecimal.ZERO);
        caixa.setTotalVendasDinheiro(BigDecimal.ZERO);
        caixa.setTotalVendasPix(BigDecimal.ZERO);
        caixa.setTotalVendasCartao(BigDecimal.ZERO);
        caixa.setTotalVendasOutros(BigDecimal.ZERO);
        caixa.setTotalEstornos(BigDecimal.ZERO);
        caixa.setTotalSuprimentos(BigDecimal.ZERO);
        caixa.setTotalSangrias(BigDecimal.ZERO);
        caixa.setObservacaoAbertura(trimOrNull(body == null ? null : body.observacao()));
        caixa.setAbertoEm(LocalDateTime.now());
        CaixaSessao salvo;
        try {
            salvo = caixaSessaoRepository.save(caixa);
            caixaSessaoRepository.flush();
        } catch (DataIntegrityViolationException ex) {
            throw new ResponseStatusException(HttpStatus.CONFLICT,
                    "Ja existe caixa aberto em operacao para este operador ou terminal.", ex);
        }

        registrarMovimento(salvo, "ABERTURA", salvo.getSaldoInicial(),
                "Fundo de troco inicial" + (salvo.getTerminalNome() != null ? " (" + salvo.getTerminalNome() + ")" : ""),
                "Caixa", salvo.getIdCaixaSessao(), null, gerenteLogin);
        if (auditTrailService != null) {
            auditTrailService.registrarPrivacidade("CAIXA_ABERTO", "CaixaSessao", salvo.getIdCaixaSessao(), "Caixa",
                    null, resumo(salvo) + ";abertoPor=" + gerenteLogin, request,
                    "Abertura administrativa de caixa operacional.");
        }
        return toResponse(salvo);
    }

    @Transactional
    public CaixaSessaoResponseDTO suprimento(Long caixaId, BigDecimal valor, String observacao, HttpServletRequest request) {
        CaixaSessao caixa = abertoPorId(caixaId, request, true);
        BigDecimal amount = positive(valor);
        caixa.setTotalSuprimentos(nvl(caixa.getTotalSuprimentos()).add(amount));
        CaixaSessao salvo = caixaSessaoRepository.save(caixa);
        registrarMovimento(salvo, "SUPRIMENTO", amount, observacao, "Caixa", salvo.getIdCaixaSessao(),
                null, privacyGuardService.currentUserLogin(request));
        if (auditTrailService != null) {
            auditTrailService.registrarPrivacidade("CAIXA_SUPRIMENTO", "CaixaSessao", salvo.getIdCaixaSessao(), "Caixa",
                    null, "valor=" + amount, request, "Suprimento de caixa.");
        }
        return toResponse(salvo);
    }

    @Transactional
    public CaixaSessaoResponseDTO sangria(Long caixaId, BigDecimal valor, String observacao, HttpServletRequest request) {
        CaixaSessao caixa = abertoPorId(caixaId, request, true);
        BigDecimal amount = positive(valor);
        if (saldoAtual(caixa).compareTo(amount) < 0) {
            throw new IllegalArgumentException("Saldo fisico em dinheiro insuficiente para sangria.");
        }
        caixa.setTotalSangrias(nvl(caixa.getTotalSangrias()).add(amount));
        CaixaSessao salvo = caixaSessaoRepository.save(caixa);
        registrarMovimento(salvo, "SANGRIA", amount, observacao, "Caixa", salvo.getIdCaixaSessao(),
                null, privacyGuardService.currentUserLogin(request));
        if (auditTrailService != null) {
            auditTrailService.registrarPrivacidade("CAIXA_SANGRIA", "CaixaSessao", salvo.getIdCaixaSessao(), "Caixa",
                    null, "valor=" + amount, request, "Sangria de caixa.");
        }
        return toResponse(salvo);
    }

    @Transactional
    public CaixaSessaoResponseDTO registrarVenda(BigDecimal valor, Long vendaId, HttpServletRequest request) {
        return registrarVendaPorModalidade(valor, BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, vendaId, request);
    }

    @Transactional
    public CaixaSessaoResponseDTO registrarVendaPorModalidade(
            BigDecimal valorDinheiro,
            BigDecimal valorPix,
            BigDecimal valorCartao,
            BigDecimal valorOutros,
            Long vendaId,
            HttpServletRequest request) {
        CaixaSessao caixa = caixaAberto(request)
                .orElseThrow(() -> new IllegalStateException("Abra o caixa antes de finalizar vendas neste perfil."));
        BigDecimal din = nonNegative(valorDinheiro);
        BigDecimal pix = nonNegative(valorPix);
        BigDecimal car = nonNegative(valorCartao);
        BigDecimal out = nonNegative(valorOutros);
        BigDecimal total = din.add(pix).add(car).add(out);
        if (total.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("Valor da movimentacao da venda deve ser maior que zero.");
        }

        caixa.setTotalVendas(nvl(caixa.getTotalVendas()).add(total));
        caixa.setTotalVendasDinheiro(nvl(caixa.getTotalVendasDinheiro()).add(din));
        caixa.setTotalVendasPix(nvl(caixa.getTotalVendasPix()).add(pix));
        caixa.setTotalVendasCartao(nvl(caixa.getTotalVendasCartao()).add(car));
        caixa.setTotalVendasOutros(nvl(caixa.getTotalVendasOutros()).add(out));
        CaixaSessao salvo = caixaSessaoRepository.save(caixa);

        String operador = privacyGuardService.currentUserLogin(request);
        if (din.signum() > 0) {
            registrarMovimento(salvo, "VENDA_DINHEIRO", din, "Recebimento em dinheiro no PDV", "Venda", vendaId, null, operador);
        }
        if (pix.signum() > 0) {
            registrarMovimento(salvo, "VENDA_PIX", pix, "Recebimento via PIX no PDV", "Venda", vendaId, null, operador);
        }
        if (car.signum() > 0) {
            registrarMovimento(salvo, "VENDA_CARTAO", car, "Recebimento em cartao no PDV", "Venda", vendaId, null, operador);
        }
        if (out.signum() > 0) {
            registrarMovimento(salvo, "VENDA_OUTROS", out, "Outros recebimentos/creditos no PDV", "Venda", vendaId, null, operador);
        }
        if (auditTrailService != null) {
            auditTrailService.registrarPrivacidadeNaTransacaoAtual("CAIXA_RECEBIMENTO_VENDA", "Venda", vendaId, "Caixa",
                    null, "dinheiro=" + din + ";pix=" + pix + ";cartao=" + car + ";outros=" + out + ";caixa=" + salvo.getIdCaixaSessao(),
                    request, "Venda integrada ao caixa.");
        }
        return toResponse(salvo);
    }

    @Transactional
    public void registrarEstornoVenda(Long caixaSessaoId, BigDecimal valorDinheiro, Long vendaId,
            Long empresaId, Long filialId, HttpServletRequest request) {
        if (caixaSessaoId == null || valorDinheiro == null || valorDinheiro.signum() <= 0) {
            return;
        }
        caixaSessaoRepository.findByIdCaixaSessaoAndEmpresaIdAndFilialId(caixaSessaoId, empresaId, filialId)
                .ifPresent(caixa -> {
                    if (caixa.getStatus() == CaixaStatus.ABERTO) {
                        caixa.setTotalEstornos(nvl(caixa.getTotalEstornos()).add(valorDinheiro));
                        caixaSessaoRepository.save(caixa);
                    }
                    registrarMovimento(caixa, "ESTORNO", valorDinheiro,
                            "Estorno por cancelamento de venda", "Venda", vendaId, null,
                            privacyGuardService.currentUserLogin(request));
                });
    }

    @Transactional
    public CaixaSessaoResponseDTO fecharComConferencia(
            Long caixaId, CaixaFecharSessaoRequestDTO body, HttpServletRequest request) {
        CaixaSessao caixa = abertoPorId(caixaId, request, true);
        if (body == null) {
            throw new IllegalArgumentException("Informe os valores conferidos e confirme a conferencia.");
        }
        if (!Boolean.TRUE.equals(body.conferenciaConfirmada())) {
            throw new IllegalArgumentException("Confirmacao manual da conferencia e obrigatoria para fechar o caixa.");
        }
        String anterior = resumo(caixa);
        String ator = privacyGuardService.currentUserLogin(request);

        BigDecimal esperadoDinheiro = saldoAtual(caixa);
        BigDecimal confDinheiro = body.conferidoDinheiro() != null
                ? nonNegative(body.conferidoDinheiro())
                : (body.valor() != null ? nonNegative(body.valor()) : esperadoDinheiro);
        BigDecimal confPix = body.conferidoPix() != null ? nonNegative(body.conferidoPix()) : nvl(caixa.getTotalVendasPix());
        BigDecimal confCartao = body.conferidoCartao() != null ? nonNegative(body.conferidoCartao()) : nvl(caixa.getTotalVendasCartao());
        BigDecimal confOutros = body.conferidoOutros() != null ? nonNegative(body.conferidoOutros()) : nvl(caixa.getTotalVendasOutros());

        BigDecimal difDinheiro = confDinheiro.subtract(esperadoDinheiro);
        BigDecimal difPix = confPix.subtract(nvl(caixa.getTotalVendasPix()));
        BigDecimal difCartao = confCartao.subtract(nvl(caixa.getTotalVendasCartao()));
        BigDecimal difOutros = confOutros.subtract(nvl(caixa.getTotalVendasOutros()));
        BigDecimal diferencaTotal = difDinheiro.add(difPix).add(difCartao).add(difOutros).setScale(2, RoundingMode.HALF_UP);

        String justificativa = trimOrNull(body.justificativa());
        if (diferencaTotal.signum() != 0 && (justificativa == null || justificativa.length() < 5)) {
            throw new IllegalArgumentException(
                    "Diferenca identificada na conferencia (" + diferencaTotal + "). Informe justificativa.");
        }

        caixa.setStatus(CaixaStatus.FECHADO);
        caixa.setCaixaAbertoUnico(null);
        caixa.setFechadoPor(ator);
        caixa.setSaldoFinal(esperadoDinheiro);
        caixa.setSaldoInformado(confDinheiro);
        caixa.setConferidoDinheiro(confDinheiro);
        caixa.setConferidoPix(confPix);
        caixa.setConferidoCartao(confCartao);
        caixa.setConferidoOutros(confOutros);
        caixa.setDiferencaFechamento(diferencaTotal);
        caixa.setConferenciaConfirmada(true);
        caixa.setJustificativaFechamento(justificativa);
        caixa.setFechadoEm(LocalDateTime.now());
        CaixaSessao salvo = caixaSessaoRepository.save(caixa);

        registrarMovimento(salvo, "FECHAMENTO", salvo.getSaldoFinal(),
                "Fechamento manual conferido por " + ator, "Caixa", salvo.getIdCaixaSessao(), null, ator);
        if (auditTrailService != null) {
            auditTrailService.registrarPrivacidade("CAIXA_FECHADO", "CaixaSessao", salvo.getIdCaixaSessao(), "Caixa",
                    anterior, resumo(salvo) + ";fechadoPor=" + ator + ";diferenca=" + diferencaTotal, request,
                    diferencaTotal.signum() == 0
                            ? "Fechamento de caixa operacional conciliado."
                            : "Fechamento de caixa com diferenca auditada.");
        }
        return toResponse(salvo);
    }

    private CaixaSessao abertoPorId(Long caixaId, HttpServletRequest request, boolean allowManagerOverride) {
        CaixaSessao caixa = caixaSessaoRepository.findByIdCaixaSessaoAndEmpresaIdAndFilialId(
                        caixaId, empresaId(request), filialId(request))
                .orElseThrow(() -> new IllegalArgumentException("Caixa nao encontrado."));
        if (caixa.getStatus() != CaixaStatus.ABERTO) {
            throw new IllegalStateException("Caixa fechado bloqueia operacoes financeiras.");
        }
        String actor = privacyGuardService.currentUserLogin(request);
        if (!actor.equals(caixa.getOperadorLogin())) {
            boolean isAdminCaixa = allowManagerOverride
                    && authorizationService != null
                    && (authorizationService.can(request, ApexPermission.CASHIER_OPEN)
                    || authorizationService.can(request, ApexPermission.CASHIER_CLOSE));
            if (!isAdminCaixa) {
                throw new AccessDeniedException("Caixa pertence a outro operador.");
            }
        }
        return caixa;
    }

    private CaixaMovimentacao registrarMovimento(CaixaSessao caixa, String tipo, BigDecimal valor, String observacao,
            String referenciaTipo, Long referenciaId, Long formaPagamentoId, String operadorLogin) {
        if (caixaMovimentacaoRepository == null) {
            return null;
        }
        CaixaMovimentacao mov = new CaixaMovimentacao();
        mov.setCaixaSessao(caixa);
        mov.setTipo(tipo);
        mov.setValor(valor);
        mov.setObservacao(observacao);
        mov.setReferenciaTipo(referenciaTipo);
        mov.setReferenciaId(referenciaId);
        mov.setEmpresaId(caixa.getEmpresaId());
        mov.setFilialId(caixa.getFilialId());
        mov.setFormaPagamentoId(formaPagamentoId);
        mov.setOperadorLogin(operadorLogin);
        mov.setCriadoEm(LocalDateTime.now());
        return caixaMovimentacaoRepository.save(mov);
    }

    private CaixaOperacaoConferenciaResponseDTO toOperacaoConferencia(CaixaOperacaoFilial op) {
        List<CaixaSessao> sessoes = caixaSessaoRepository
                .findByOperacaoFilialIdAndEmpresaIdAndFilialIdOrderByAbertoEmDesc(
                        op.getIdCaixaOperacao(), op.getEmpresaId(), op.getFilialId());
        List<CaixaSessaoResponseDTO> sessoesDto = sessoes.stream().map(this::toResponse).toList();

        BigDecimal espDinheiro = BigDecimal.ZERO;
        BigDecimal espPix = BigDecimal.ZERO;
        BigDecimal espCartao = BigDecimal.ZERO;
        BigDecimal espOutros = BigDecimal.ZERO;
        BigDecimal totSuprimentos = BigDecimal.ZERO;
        BigDecimal totSangrias = BigDecimal.ZERO;
        BigDecimal totEstornos = BigDecimal.ZERO;
        int abertos = 0;
        int fechados = 0;
        List<String> impedimentos = new ArrayList<>();

        for (CaixaSessao s : sessoes) {
            espDinheiro = espDinheiro.add(saldoAtual(s));
            espPix = espPix.add(nvl(s.getTotalVendasPix()));
            espCartao = espCartao.add(nvl(s.getTotalVendasCartao()));
            espOutros = espOutros.add(nvl(s.getTotalVendasOutros()));
            totSuprimentos = totSuprimentos.add(nvl(s.getTotalSuprimentos()));
            totSangrias = totSangrias.add(nvl(s.getTotalSangrias()));
            totEstornos = totEstornos.add(nvl(s.getTotalEstornos()));
            if (s.getStatus() == CaixaStatus.ABERTO) {
                abertos++;
                impedimentos.add("Caixa em aberto: "
                        + (s.getTerminalNome() != null ? s.getTerminalNome() : "#" + s.getIdCaixaSessao())
                        + " (operador " + s.getOperadorLogin() + ")");
            } else {
                fechados++;
            }
        }

        return new CaixaOperacaoConferenciaResponseDTO(
                op.getIdCaixaOperacao(),
                op.getEmpresaId(),
                op.getFilialId(),
                op.getFilialCnpj(),
                op.getStatus().name(),
                op.getAbertoPor(),
                op.getAbertoEm(),
                op.getFechadoPor(),
                op.getFechadoEm(),
                espDinheiro,
                espPix,
                espCartao,
                espOutros,
                totSuprimentos,
                totSangrias,
                totEstornos,
                op.getTotalConferidoDinheiro(),
                op.getTotalConferidoPix(),
                op.getTotalConferidoCartao(),
                op.getTotalConferidoOutros(),
                op.getTotalDiferenca(),
                op.isConferenciaConfirmada(),
                op.getJustificativaFechamento(),
                abertos,
                fechados,
                impedimentos,
                sessoesDto);
    }

    public CaixaSessaoResponseDTO mapSessaoResponse(CaixaSessao caixa) {
        return toResponse(caixa);
    }

    public CaixaMovimentacaoResponseDTO mapMovimentoResponse(CaixaMovimentacao mov) {
        return toMovimentoResponse(mov);
    }

    private CaixaSessaoResponseDTO toResponse(CaixaSessao caixa) {
        List<CaixaMovimentacaoResponseDTO> movimentacoes = (caixa.getIdCaixaSessao() == null || caixaMovimentacaoRepository == null)
                ? List.of()
                : caixaMovimentacaoRepository.findByCaixaSessaoIdCaixaSessaoOrderByCriadoEmDesc(caixa.getIdCaixaSessao())
                        .stream()
                        .map(this::toMovimentoResponse)
                        .toList();
        return new CaixaSessaoResponseDTO(
                caixa.getIdCaixaSessao(),
                caixa.getOperadorLogin(),
                caixa.getEmpresaId(),
                caixa.getFilialId(),
                caixa.getStatus().name(),
                caixa.getSaldoInicial(),
                caixa.getTotalVendas(),
                caixa.getTotalSuprimentos(),
                caixa.getTotalSangrias(),
                saldoAtual(caixa),
                caixa.getSaldoFinal(),
                caixa.getSaldoInformado(),
                caixa.getDiferencaFechamento(),
                caixa.getAbertoEm(),
                caixa.getFechadoEm(),
                movimentacoes,
                resumoPagamentos(caixa),
                caixa.getOperacaoFilialId(),
                caixa.getTerminalId(),
                caixa.getTerminalNome(),
                caixa.getAbertoPor(),
                caixa.getFechadoPor(),
                nvl(caixa.getValorTrocoInicial()),
                nvl(caixa.getTotalVendasDinheiro()),
                nvl(caixa.getTotalVendasPix()),
                nvl(caixa.getTotalVendasCartao()),
                nvl(caixa.getTotalVendasOutros()),
                nvl(caixa.getTotalEstornos()),
                caixa.getConferidoDinheiro(),
                caixa.getConferidoPix(),
                caixa.getConferidoCartao(),
                caixa.getConferidoOutros(),
                caixa.isConferenciaConfirmada(),
                caixa.getJustificativaFechamento(),
                caixa.getObservacaoAbertura());
    }

    private List<CaixaFormaPagamentoResumoDTO> resumoPagamentos(CaixaSessao caixa) {
        if (caixa.getIdCaixaSessao() == null || vendaPagamentoRepository == null) {
            return List.of();
        }
        Map<Long, CaixaFormaPagamentoResumoDTO> totais = new LinkedHashMap<>();
        vendaPagamentoRepository.findByVendaCaixaSessaoIdAndVendaEmpresaIdAndVendaFilialId(
                caixa.getIdCaixaSessao(), caixa.getEmpresaId(), caixa.getFilialId()).forEach(p -> {
            if ("CANCELADO".equalsIgnoreCase(p.getStatusPagamento())) {
                return;
            }
            Long id = p.getFormaPagamento().getIdFormaPagamento();
            CaixaFormaPagamentoResumoDTO atual = totais.get(id);
            totais.put(id, new CaixaFormaPagamentoResumoDTO(id, p.getFormaPagamento().getNome(),
                    (atual == null ? BigDecimal.ZERO : atual.total()).add(nvl(p.getValorPago())),
                    (atual == null ? 0L : atual.quantidadePagamentos()) + 1));
        });
        return List.copyOf(totais.values());
    }

    private CaixaMovimentacaoResponseDTO toMovimentoResponse(CaixaMovimentacao mov) {
        return new CaixaMovimentacaoResponseDTO(
                mov.getIdCaixaMovimentacao(),
                mov.getTipo(),
                mov.getValor(),
                mov.getObservacao(),
                mov.getReferenciaTipo(),
                mov.getReferenciaId(),
                mov.getCriadoEm());
    }

    private BigDecimal saldoAtual(CaixaSessao caixa) {
        return nvl(caixa.getSaldoInicial())
                .add(nvl(caixa.getTotalVendasDinheiro()))
                .add(nvl(caixa.getTotalSuprimentos()))
                .subtract(nvl(caixa.getTotalSangrias()))
                .subtract(nvl(caixa.getTotalEstornos()));
    }

    private BigDecimal positive(BigDecimal value) {
        BigDecimal amount = nonNegative(value);
        if (amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalArgumentException("Valor deve ser maior que zero.");
        }
        return amount;
    }

    private BigDecimal nonNegative(BigDecimal value) {
        BigDecimal amount = value == null ? BigDecimal.ZERO : value;
        if (amount.compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalArgumentException("Valor nao pode ser negativo.");
        }
        return amount;
    }

    private BigDecimal nvl(BigDecimal value) {
        return value == null ? BigDecimal.ZERO : value;
    }

    private String trimOrNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private Long empresaId(HttpServletRequest request) {
        Long value = privacyGuardService.currentEmpresaId(request);
        if (value == null) {
            throw new AccessDeniedException("Empresa ativa ausente.");
        }
        return value;
    }

    private Long filialId(HttpServletRequest request) {
        Long value = privacyGuardService.currentFilialId(request);
        if (value == null) {
            throw new AccessDeniedException("Filial ativa ausente.");
        }
        return value;
    }

    private String resumo(CaixaSessao caixa) {
        return "id=" + caixa.getIdCaixaSessao()
                + ";status=" + caixa.getStatus()
                + ";saldoAtual=" + saldoAtual(caixa)
                + ";operador=" + caixa.getOperadorLogin();
    }
}
