package com.apexgestor.logistica.cadastro;

import Model.ModalidadeEntrega;
import Repository.UsuarioRepository;
import com.apexgestor.comercial.config.ComercialTenantSupport;
import com.apexgestor.financeiro.analitico.TenantSpecificationUtils;
import com.apexgestor.logistica.cadastro.LogisticaCadastroDtos.*;
import com.apexgestor.shared.pagination.PageResponse;
import jakarta.persistence.EntityNotFoundException;
import jakarta.servlet.http.HttpServletRequest;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class LogisticaCadastroService {

    private final LogisticaVeiculoRepository veiculoRepository;
    private final LogisticaMotoristaRepository motoristaRepository;
    private final LogisticaAjudanteRepository ajudanteRepository;
    private final LogisticaRegiaoEntregaRepository regiaoRepository;
    private final LogisticaRotaRepository rotaRepository;
    private final LogisticaRotaBairroRepository rotaBairroRepository;
    private final LogisticaDepositoEnderecoRepository depositoEnderecoRepository;
    private final LogisticaJanelaAtendimentoRepository janelaRepository;
    private final LogisticaBloqueioCalendarioRepository bloqueioRepository;
    private final LogisticaMotivoOcorrenciaRepository motivoRepository;
    private final UsuarioRepository usuarioRepository;
    private final ComercialTenantSupport tenantSupport;

    public LogisticaCadastroService(
            LogisticaVeiculoRepository veiculoRepository,
            LogisticaMotoristaRepository motoristaRepository,
            LogisticaAjudanteRepository ajudanteRepository,
            LogisticaRegiaoEntregaRepository regiaoRepository,
            LogisticaRotaRepository rotaRepository,
            LogisticaRotaBairroRepository rotaBairroRepository,
            LogisticaDepositoEnderecoRepository depositoEnderecoRepository,
            LogisticaJanelaAtendimentoRepository janelaRepository,
            LogisticaBloqueioCalendarioRepository bloqueioRepository,
            LogisticaMotivoOcorrenciaRepository motivoRepository,
            UsuarioRepository usuarioRepository,
            ComercialTenantSupport tenantSupport) {
        this.veiculoRepository = veiculoRepository;
        this.motoristaRepository = motoristaRepository;
        this.ajudanteRepository = ajudanteRepository;
        this.regiaoRepository = regiaoRepository;
        this.rotaRepository = rotaRepository;
        this.rotaBairroRepository = rotaBairroRepository;
        this.depositoEnderecoRepository = depositoEnderecoRepository;
        this.janelaRepository = janelaRepository;
        this.bloqueioRepository = bloqueioRepository;
        this.motivoRepository = motivoRepository;
        this.usuarioRepository = usuarioRepository;
        this.tenantSupport = tenantSupport;
    }

    // --- Veiculos ---
    @Transactional(readOnly = true)
    public PageResponse<VeiculoResponse> listarVeiculos(
            String q, Boolean ativo, Long empresaId, Long filialId, Pageable pageable) {
        Specification<LogisticaVeiculo> spec = TenantSpecificationUtils.combine(
                TenantSpecificationUtils.byTenant(empresaId, filialId),
                ativoSpec(ativo),
                TenantSpecificationUtils.textSearch(q, "placa", "modelo", "tipoVeiculo"));
        return PageResponse.from(veiculoRepository.findAll(spec, pageable), VeiculoResponse::from);
    }

    @Transactional(readOnly = true)
    public VeiculoResponse obterVeiculo(Long id, Long empresaId, Long filialId) {
        return VeiculoResponse.from(veiculoRepository
                .findByIdLogisticaVeiculoAndEmpresaIdAndFilialId(id, empresaId, filialId)
                .orElseThrow(() -> new EntityNotFoundException("Veiculo nao encontrado.")));
    }

    @Transactional
    public VeiculoResponse salvarVeiculo(
            Long id, VeiculoRequest req, Long empresaId, Long filialId, String userLogin, HttpServletRequest http) {
        String placa = req.placa().trim().toUpperCase(Locale.ROOT);
        LogisticaVeiculo entity = id == null
                ? new LogisticaVeiculo()
                : veiculoRepository.findByIdLogisticaVeiculoAndEmpresaIdAndFilialId(id, empresaId, filialId)
                        .orElseThrow(() -> new EntityNotFoundException("Veiculo nao encontrado."));
        if ((id == null || !placa.equalsIgnoreCase(entity.getPlaca()))
                && veiculoRepository.existsByPlacaAndEmpresaIdAndFilialId(placa, empresaId, filialId)) {
            throw new IllegalArgumentException("Ja existe veiculo com a placa " + placa + " nesta filial.");
        }
        entity.setEmpresaId(empresaId);
        entity.setFilialId(filialId);
        entity.setPlaca(placa);
        entity.setModelo(req.modelo().trim());
        entity.setTipoVeiculo(defaultStr(req.tipoVeiculo(), "CAMINHAO_TOCO").toUpperCase(Locale.ROOT));
        entity.setTaraKg(nvl(req.taraKg()).setScale(4, RoundingMode.HALF_UP));
        entity.setCapacidadePesoKg(req.capacidadePesoKg().setScale(4, RoundingMode.HALF_UP));
        entity.setCapacidadeVolumeM3(req.capacidadeVolumeM3().setScale(6, RoundingMode.HALF_UP));
        entity.setCapacidadePaletes(req.capacidadePaletes() != null ? req.capacidadePaletes() : 0);
        entity.setStatus(defaultStr(req.status(), entity.getStatus()).toUpperCase(Locale.ROOT));
        entity.setObservacoes(trimOrNull(req.observacoes()));
        if (req.ativo() != null) {
            entity.setAtivo(req.ativo());
        }
        if (id == null) {
            entity.setCriadoPor(userLogin);
        }
        LogisticaVeiculo saved = veiculoRepository.save(entity);
        tenantSupport.audit("LOGISTICA_VEICULO_SALVO", "LogisticaVeiculo", saved.getIdLogisticaVeiculo(),
                null, "placa=" + saved.getPlaca(), http, "Cadastro/atualizacao de veiculo.");
        return VeiculoResponse.from(saved);
    }

    @Transactional
    public VeiculoResponse desativarVeiculo(Long id, Long empresaId, Long filialId, HttpServletRequest http) {
        LogisticaVeiculo entity = veiculoRepository
                .findByIdLogisticaVeiculoAndEmpresaIdAndFilialId(id, empresaId, filialId)
                .orElseThrow(() -> new EntityNotFoundException("Veiculo nao encontrado."));
        entity.setAtivo(false);
        entity.setStatus("INATIVO");
        LogisticaVeiculo saved = veiculoRepository.save(entity);
        tenantSupport.audit("LOGISTICA_VEICULO_DESATIVADO", "LogisticaVeiculo", id, null, "ativo=false",
                http, "Desativacao de veiculo.");
        return VeiculoResponse.from(saved);
    }

    // --- Motoristas ---
    @Transactional(readOnly = true)
    public PageResponse<MotoristaResponse> listarMotoristas(
            String q, Boolean ativo, Long empresaId, Long filialId, Pageable pageable) {
        Specification<LogisticaMotorista> spec = TenantSpecificationUtils.combine(
                TenantSpecificationUtils.byTenant(empresaId, filialId),
                ativoSpec(ativo),
                TenantSpecificationUtils.textSearch(q, "nome", "cpf", "cnh"));
        return PageResponse.from(motoristaRepository.findAll(spec, pageable), MotoristaResponse::from);
    }

    @Transactional(readOnly = true)
    public MotoristaResponse obterMotorista(Long id, Long empresaId, Long filialId) {
        return MotoristaResponse.from(motoristaRepository
                .findByIdLogisticaMotoristaAndEmpresaIdAndFilialId(id, empresaId, filialId)
                .orElseThrow(() -> new EntityNotFoundException("Motorista nao encontrado.")));
    }

    @Transactional
    public MotoristaResponse salvarMotorista(
            Long id, MotoristaRequest req, Long empresaId, Long filialId, String userLogin, HttpServletRequest http) {
        String cpf = req.cpf().replaceAll("\\D", "");
        if (cpf.length() != 11) {
            throw new IllegalArgumentException("CPF de motorista invalido (11 digitos obrigatorios).");
        }
        LogisticaMotorista entity = id == null
                ? new LogisticaMotorista()
                : motoristaRepository.findByIdLogisticaMotoristaAndEmpresaIdAndFilialId(id, empresaId, filialId)
                        .orElseThrow(() -> new EntityNotFoundException("Motorista nao encontrado."));
        if ((id == null || !cpf.equals(entity.getCpf()))
                && motoristaRepository.existsByCpfAndEmpresaIdAndFilialId(cpf, empresaId, filialId)) {
            throw new IllegalArgumentException("Ja existe motorista cadastrado com este CPF na filial.");
        }
        validarUsuarioNoTenant(req.usuarioId(), empresaId, filialId);
        entity.setEmpresaId(empresaId);
        entity.setFilialId(filialId);
        entity.setUsuarioId(req.usuarioId());
        entity.setNome(req.nome().trim());
        entity.setCpf(cpf);
        entity.setCnh(req.cnh().trim().toUpperCase(Locale.ROOT));
        entity.setCategoriaCnh(req.categoriaCnh().trim().toUpperCase(Locale.ROOT));
        entity.setValidadeCnh(req.validadeCnh());
        entity.setTelefone(trimOrNull(req.telefone()));
        entity.setStatus(defaultStr(req.status(), entity.getStatus()).toUpperCase(Locale.ROOT));
        if (req.ativo() != null) {
            entity.setAtivo(req.ativo());
        }
        if (id == null) {
            entity.setCriadoPor(userLogin);
        }
        LogisticaMotorista saved = motoristaRepository.save(entity);
        tenantSupport.audit("LOGISTICA_MOTORISTA_SALVO", "LogisticaMotorista", saved.getIdLogisticaMotorista(),
                null, "nome=" + saved.getNome(), http, "Cadastro/atualizacao de motorista.");
        return MotoristaResponse.from(saved);
    }

    @Transactional
    public MotoristaResponse desativarMotorista(Long id, Long empresaId, Long filialId, HttpServletRequest http) {
        LogisticaMotorista entity = motoristaRepository
                .findByIdLogisticaMotoristaAndEmpresaIdAndFilialId(id, empresaId, filialId)
                .orElseThrow(() -> new EntityNotFoundException("Motorista nao encontrado."));
        entity.setAtivo(false);
        entity.setStatus("INATIVO");
        LogisticaMotorista saved = motoristaRepository.save(entity);
        tenantSupport.audit("LOGISTICA_MOTORISTA_DESATIVADO", "LogisticaMotorista", id, null, "ativo=false",
                http, "Desativacao de motorista.");
        return MotoristaResponse.from(saved);
    }

    // --- Ajudantes ---
    @Transactional(readOnly = true)
    public PageResponse<AjudanteResponse> listarAjudantes(
            String q, Boolean ativo, Long empresaId, Long filialId, Pageable pageable) {
        Specification<LogisticaAjudante> spec = TenantSpecificationUtils.combine(
                TenantSpecificationUtils.byTenant(empresaId, filialId),
                ativoSpec(ativo),
                TenantSpecificationUtils.textSearch(q, "nome", "documento"));
        return PageResponse.from(ajudanteRepository.findAll(spec, pageable), AjudanteResponse::from);
    }

    @Transactional(readOnly = true)
    public AjudanteResponse obterAjudante(Long id, Long empresaId, Long filialId) {
        return AjudanteResponse.from(ajudanteRepository
                .findByIdLogisticaAjudanteAndEmpresaIdAndFilialId(id, empresaId, filialId)
                .orElseThrow(() -> new EntityNotFoundException("Ajudante nao encontrado.")));
    }

    @Transactional
    public AjudanteResponse salvarAjudante(
            Long id, AjudanteRequest req, Long empresaId, Long filialId, String userLogin, HttpServletRequest http) {
        validarUsuarioNoTenant(req.usuarioId(), empresaId, filialId);
        LogisticaAjudante entity = id == null
                ? new LogisticaAjudante()
                : ajudanteRepository.findByIdLogisticaAjudanteAndEmpresaIdAndFilialId(id, empresaId, filialId)
                        .orElseThrow(() -> new EntityNotFoundException("Ajudante nao encontrado."));
        entity.setEmpresaId(empresaId);
        entity.setFilialId(filialId);
        entity.setUsuarioId(req.usuarioId());
        entity.setNome(req.nome().trim());
        entity.setDocumento(trimOrNull(req.documento()));
        entity.setTelefone(trimOrNull(req.telefone()));
        entity.setStatus(defaultStr(req.status(), entity.getStatus()).toUpperCase(Locale.ROOT));
        if (req.ativo() != null) {
            entity.setAtivo(req.ativo());
        }
        if (id == null) {
            entity.setCriadoPor(userLogin);
        }
        LogisticaAjudante saved = ajudanteRepository.save(entity);
        tenantSupport.audit("LOGISTICA_AJUDANTE_SALVO", "LogisticaAjudante", saved.getIdLogisticaAjudante(),
                null, "nome=" + saved.getNome(), http, "Cadastro/atualizacao de ajudante.");
        return AjudanteResponse.from(saved);
    }

    @Transactional
    public AjudanteResponse desativarAjudante(Long id, Long empresaId, Long filialId, HttpServletRequest http) {
        LogisticaAjudante entity = ajudanteRepository
                .findByIdLogisticaAjudanteAndEmpresaIdAndFilialId(id, empresaId, filialId)
                .orElseThrow(() -> new EntityNotFoundException("Ajudante nao encontrado."));
        entity.setAtivo(false);
        entity.setStatus("INATIVO");
        LogisticaAjudante saved = ajudanteRepository.save(entity);
        tenantSupport.audit("LOGISTICA_AJUDANTE_DESATIVADO", "LogisticaAjudante", id, null, "ativo=false",
                http, "Desativacao de ajudante.");
        return AjudanteResponse.from(saved);
    }

    // --- Regioes ---
    @Transactional(readOnly = true)
    public PageResponse<RegiaoEntregaResponse> listarRegioes(
            String q, Boolean ativo, Long empresaId, Long filialId, Pageable pageable) {
        Specification<LogisticaRegiaoEntrega> spec = TenantSpecificationUtils.combine(
                TenantSpecificationUtils.byTenant(empresaId, filialId),
                ativoSpec(ativo),
                TenantSpecificationUtils.textSearch(q, "codigo", "nome", "cidade"));
        return PageResponse.from(regiaoRepository.findAll(spec, pageable), RegiaoEntregaResponse::from);
    }

    @Transactional(readOnly = true)
    public RegiaoEntregaResponse obterRegiao(Long id, Long empresaId, Long filialId) {
        return RegiaoEntregaResponse.from(regiaoRepository
                .findByIdLogisticaRegiaoEntregaAndEmpresaIdAndFilialId(id, empresaId, filialId)
                .orElseThrow(() -> new EntityNotFoundException("Regiao de entrega nao encontrada.")));
    }

    @Transactional
    public RegiaoEntregaResponse salvarRegiao(
            Long id, RegiaoEntregaRequest req, Long empresaId, Long filialId, String userLogin, HttpServletRequest http) {
        String codigo = req.codigo().trim().toUpperCase(Locale.ROOT);
        LogisticaRegiaoEntrega entity = id == null
                ? new LogisticaRegiaoEntrega()
                : regiaoRepository.findByIdLogisticaRegiaoEntregaAndEmpresaIdAndFilialId(id, empresaId, filialId)
                        .orElseThrow(() -> new EntityNotFoundException("Regiao de entrega nao encontrada."));
        if ((id == null || !codigo.equalsIgnoreCase(entity.getCodigo()))
                && regiaoRepository.existsByCodigoAndEmpresaIdAndFilialId(codigo, empresaId, filialId)) {
            throw new IllegalArgumentException("Ja existe regiao com codigo " + codigo + ".");
        }
        entity.setEmpresaId(empresaId);
        entity.setFilialId(filialId);
        entity.setCodigo(codigo);
        entity.setNome(req.nome().trim());
        entity.setCidade(trimOrNull(req.cidade()));
        entity.setUf(req.uf() != null && !req.uf().isBlank() ? req.uf().trim().toUpperCase(Locale.ROOT) : null);
        entity.setCepInicio(trimOrNull(req.cepInicio()));
        entity.setCepFim(trimOrNull(req.cepFim()));
        entity.setValorFreteBase(nvl(req.valorFreteBase()).setScale(2, RoundingMode.HALF_UP));
        entity.setPrazoPadraoDias(req.prazoPadraoDias() != null ? req.prazoPadraoDias() : 1);
        entity.setCapacidadePadraoPedidos(req.capacidadePadraoPedidos() != null ? req.capacidadePadraoPedidos() : 20);
        entity.setCapacidadePadraoPesoKg(req.capacidadePadraoPesoKg() != null
                ? req.capacidadePadraoPesoKg().setScale(4, RoundingMode.HALF_UP) : new BigDecimal("5000.0000"));
        entity.setCapacidadePadraoVolumeM3(req.capacidadePadraoVolumeM3() != null
                ? req.capacidadePadraoVolumeM3().setScale(6, RoundingMode.HALF_UP) : new BigDecimal("30.000000"));
        if (req.ativo() != null) {
            entity.setAtivo(req.ativo());
        }
        if (id == null) {
            entity.setCriadoPor(userLogin);
        }
        LogisticaRegiaoEntrega saved = regiaoRepository.save(entity);
        tenantSupport.audit("LOGISTICA_REGIAO_SALVA", "LogisticaRegiaoEntrega", saved.getIdLogisticaRegiaoEntrega(),
                null, "codigo=" + saved.getCodigo(), http, "Cadastro/atualizacao de regiao de entrega.");
        return RegiaoEntregaResponse.from(saved);
    }

    @Transactional
    public RegiaoEntregaResponse desativarRegiao(Long id, Long empresaId, Long filialId, HttpServletRequest http) {
        LogisticaRegiaoEntrega entity = regiaoRepository
                .findByIdLogisticaRegiaoEntregaAndEmpresaIdAndFilialId(id, empresaId, filialId)
                .orElseThrow(() -> new EntityNotFoundException("Regiao de entrega nao encontrada."));
        entity.setAtivo(false);
        LogisticaRegiaoEntrega saved = regiaoRepository.save(entity);
        tenantSupport.audit("LOGISTICA_REGIAO_DESATIVADA", "LogisticaRegiaoEntrega", id, null, "ativo=false",
                http, "Desativacao de regiao de entrega.");
        return RegiaoEntregaResponse.from(saved);
    }

    // --- Rotas e Bairros ---
    @Transactional(readOnly = true)
    public PageResponse<RotaResponse> listarRotas(
            String q, Boolean ativo, Long empresaId, Long filialId, Pageable pageable) {
        Specification<LogisticaRota> spec = TenantSpecificationUtils.combine(
                TenantSpecificationUtils.byTenant(empresaId, filialId),
                ativoSpec(ativo),
                TenantSpecificationUtils.textSearch(q, "codigo", "nome"));
        Page<LogisticaRota> page = rotaRepository.findAll(spec, pageable);
        List<Long> ids = page.getContent().stream().map(LogisticaRota::getIdLogisticaRota).toList();
        Map<Long, List<LogisticaRotaBairro>> bairrosPorRota = ids.isEmpty()
                ? Map.of()
                : rotaBairroRepository.findByRotaIdInAndEmpresaIdAndFilialIdOrderByOrdemAtendimentoAsc(ids, empresaId, filialId)
                        .stream().collect(Collectors.groupingBy(LogisticaRotaBairro::getRotaId));
        return PageResponse.from(page, r -> RotaResponse.from(r, bairrosPorRota.getOrDefault(r.getIdLogisticaRota(), List.of())));
    }

    @Transactional(readOnly = true)
    public RotaResponse obterRota(Long id, Long empresaId, Long filialId) {
        LogisticaRota rota = rotaRepository.findByIdLogisticaRotaAndEmpresaIdAndFilialId(id, empresaId, filialId)
                .orElseThrow(() -> new EntityNotFoundException("Rota nao encontrada."));
        List<LogisticaRotaBairro> bairros = rotaBairroRepository
                .findByRotaIdAndEmpresaIdAndFilialIdOrderByOrdemAtendimentoAsc(id, empresaId, filialId);
        return RotaResponse.from(rota, bairros);
    }

    @Transactional
    public RotaResponse salvarRota(
            Long id, RotaRequest req, Long empresaId, Long filialId, String userLogin, HttpServletRequest http) {
        String codigo = req.codigo().trim().toUpperCase(Locale.ROOT);
        if (req.regiaoId() != null) {
            regiaoRepository.findByIdLogisticaRegiaoEntregaAndEmpresaIdAndFilialId(req.regiaoId(), empresaId, filialId)
                    .orElseThrow(() -> new IllegalArgumentException("Regiao #" + req.regiaoId() + " nao encontrada."));
        }
        LogisticaRota entity = id == null
                ? new LogisticaRota()
                : rotaRepository.findByIdLogisticaRotaAndEmpresaIdAndFilialId(id, empresaId, filialId)
                        .orElseThrow(() -> new EntityNotFoundException("Rota nao encontrada."));
        if ((id == null || !codigo.equalsIgnoreCase(entity.getCodigo()))
                && rotaRepository.existsByCodigoAndEmpresaIdAndFilialId(codigo, empresaId, filialId)) {
            throw new IllegalArgumentException("Ja existe rota com codigo " + codigo + ".");
        }
        entity.setEmpresaId(empresaId);
        entity.setFilialId(filialId);
        entity.setRegiaoId(req.regiaoId());
        entity.setCodigo(codigo);
        entity.setNome(req.nome().trim());
        entity.setDiasSemana(defaultStr(req.diasSemana(), "SEG,TER,QUA,QUI,SEX,SAB").toUpperCase(Locale.ROOT));
        entity.setTurnoPadrao(defaultStr(req.turnoPadrao(), "MANHA").toUpperCase(Locale.ROOT));
        entity.setDistanciaEstimadaKm(req.distanciaEstimadaKm());
        entity.setTempoEstimadoMin(req.tempoEstimadoMin());
        if (req.ativo() != null) {
            entity.setAtivo(req.ativo());
        }
        if (id == null) {
            entity.setCriadoPor(userLogin);
        }
        LogisticaRota saved = rotaRepository.save(entity);
        List<LogisticaRotaBairro> bairrosSalvos;
        if (req.bairros() != null) {
            if (id != null) {
                rotaBairroRepository.deleteByRotaIdAndEmpresaIdAndFilialId(saved.getIdLogisticaRota(), empresaId, filialId);
            }
            List<LogisticaRotaBairro> novos = new ArrayList<>();
            int ordem = 1;
            for (RotaBairroRequest b : req.bairros()) {
                LogisticaRotaBairro rb = new LogisticaRotaBairro();
                rb.setEmpresaId(empresaId);
                rb.setFilialId(filialId);
                rb.setRotaId(saved.getIdLogisticaRota());
                rb.setBairro(b.bairro().trim());
                rb.setCidade(b.cidade().trim());
                rb.setUf(b.uf().trim().toUpperCase(Locale.ROOT));
                rb.setCepPrefixo(trimOrNull(b.cepPrefixo()));
                rb.setOrdemAtendimento(b.ordemAtendimento() != null ? b.ordemAtendimento() : ordem++);
                novos.add(rb);
            }
            bairrosSalvos = rotaBairroRepository.saveAll(novos);
        } else {
            bairrosSalvos = rotaBairroRepository.findByRotaIdAndEmpresaIdAndFilialIdOrderByOrdemAtendimentoAsc(
                    saved.getIdLogisticaRota(), empresaId, filialId);
        }
        tenantSupport.audit("LOGISTICA_ROTA_SALVA", "LogisticaRota", saved.getIdLogisticaRota(),
                null, "codigo=" + saved.getCodigo(), http, "Cadastro/atualizacao de rota.");
        return RotaResponse.from(saved, bairrosSalvos);
    }

    @Transactional
    public RotaResponse desativarRota(Long id, Long empresaId, Long filialId, HttpServletRequest http) {
        LogisticaRota entity = rotaRepository.findByIdLogisticaRotaAndEmpresaIdAndFilialId(id, empresaId, filialId)
                .orElseThrow(() -> new EntityNotFoundException("Rota nao encontrada."));
        entity.setAtivo(false);
        LogisticaRota saved = rotaRepository.save(entity);
        List<LogisticaRotaBairro> bairros = rotaBairroRepository
                .findByRotaIdAndEmpresaIdAndFilialIdOrderByOrdemAtendimentoAsc(id, empresaId, filialId);
        tenantSupport.audit("LOGISTICA_ROTA_DESATIVADA", "LogisticaRota", id, null, "ativo=false",
                http, "Desativacao de rota.");
        return RotaResponse.from(saved, bairros);
    }

    // --- Enderecos de Estoque ---
    @Transactional(readOnly = true)
    public PageResponse<DepositoEnderecoResponse> listarEnderecosEstoque(
            String q, Boolean ativo, Long empresaId, Long filialId, Pageable pageable) {
        Specification<LogisticaDepositoEndereco> spec = TenantSpecificationUtils.combine(
                TenantSpecificationUtils.byTenant(empresaId, filialId),
                ativoSpec(ativo),
                TenantSpecificationUtils.textSearch(q, "codigo", "deposito", "rua", "tipoArea"));
        return PageResponse.from(depositoEnderecoRepository.findAll(spec, pageable), DepositoEnderecoResponse::from);
    }

    @Transactional(readOnly = true)
    public DepositoEnderecoResponse obterEnderecoEstoque(Long id, Long empresaId, Long filialId) {
        return DepositoEnderecoResponse.from(depositoEnderecoRepository
                .findByIdLogisticaDepositoEnderecoAndEmpresaIdAndFilialId(id, empresaId, filialId)
                .orElseThrow(() -> new EntityNotFoundException("Endereco de deposito nao encontrado.")));
    }

    @Transactional
    public DepositoEnderecoResponse salvarEnderecoEstoque(
            Long id, DepositoEnderecoRequest req, Long empresaId, Long filialId, String userLogin, HttpServletRequest http) {
        String codigo = req.codigo().trim().toUpperCase(Locale.ROOT);
        LogisticaDepositoEndereco entity = id == null
                ? new LogisticaDepositoEndereco()
                : depositoEnderecoRepository.findByIdLogisticaDepositoEnderecoAndEmpresaIdAndFilialId(id, empresaId, filialId)
                        .orElseThrow(() -> new EntityNotFoundException("Endereco de deposito nao encontrado."));
        if ((id == null || !codigo.equalsIgnoreCase(entity.getCodigo()))
                && depositoEnderecoRepository.existsByCodigoAndEmpresaIdAndFilialId(codigo, empresaId, filialId)) {
            throw new IllegalArgumentException("Ja existe endereco de estoque com codigo " + codigo + ".");
        }
        entity.setEmpresaId(empresaId);
        entity.setFilialId(filialId);
        entity.setCodigo(codigo);
        entity.setDeposito(defaultStr(req.deposito(), "PRINCIPAL").toUpperCase(Locale.ROOT));
        entity.setRua(req.rua().trim().toUpperCase(Locale.ROOT));
        entity.setPredio(trimOrNull(req.predio()));
        entity.setNivel(trimOrNull(req.nivel()));
        entity.setApartamento(trimOrNull(req.apartamento()));
        entity.setTipoArea(defaultStr(req.tipoArea(), "EXPEDICAO").toUpperCase(Locale.ROOT));
        entity.setCapacidadePesoKg(req.capacidadePesoKg());
        entity.setCapacidadeVolumeM3(req.capacidadeVolumeM3());
        entity.setOrdemPicking(req.ordemPicking() != null ? req.ordemPicking() : 100);
        if (req.ativo() != null) {
            entity.setAtivo(req.ativo());
        }
        if (id == null) {
            entity.setCriadoPor(userLogin);
        }
        LogisticaDepositoEndereco saved = depositoEnderecoRepository.save(entity);
        tenantSupport.audit("LOGISTICA_END_ESTOQUE_SALVO", "LogisticaDepositoEndereco",
                saved.getIdLogisticaDepositoEndereco(), null, "codigo=" + saved.getCodigo(),
                http, "Cadastro/atualizacao de endereco fisico de deposito.");
        return DepositoEnderecoResponse.from(saved);
    }

    @Transactional
    public DepositoEnderecoResponse desativarEnderecoEstoque(Long id, Long empresaId, Long filialId, HttpServletRequest http) {
        LogisticaDepositoEndereco entity = depositoEnderecoRepository
                .findByIdLogisticaDepositoEnderecoAndEmpresaIdAndFilialId(id, empresaId, filialId)
                .orElseThrow(() -> new EntityNotFoundException("Endereco de deposito nao encontrado."));
        entity.setAtivo(false);
        LogisticaDepositoEndereco saved = depositoEnderecoRepository.save(entity);
        tenantSupport.audit("LOGISTICA_END_ESTOQUE_DESATIVADO", "LogisticaDepositoEndereco", id, null, "ativo=false",
                http, "Desativacao de endereco de deposito.");
        return DepositoEnderecoResponse.from(saved);
    }

    // --- Janelas de Atendimento ---
    @Transactional(readOnly = true)
    public PageResponse<JanelaAtendimentoResponse> listarJanelas(
            String q, Boolean ativo, Long empresaId, Long filialId, Pageable pageable) {
        Specification<LogisticaJanelaAtendimento> spec = TenantSpecificationUtils.combine(
                TenantSpecificationUtils.byTenant(empresaId, filialId),
                ativoSpec(ativo),
                TenantSpecificationUtils.textSearch(q, "codigo", "nome"));
        return PageResponse.from(janelaRepository.findAll(spec, pageable), JanelaAtendimentoResponse::from);
    }

    @Transactional(readOnly = true)
    public JanelaAtendimentoResponse obterJanela(Long id, Long empresaId, Long filialId) {
        return JanelaAtendimentoResponse.from(janelaRepository
                .findByIdLogisticaJanelaAtendimentoAndEmpresaIdAndFilialId(id, empresaId, filialId)
                .orElseThrow(() -> new EntityNotFoundException("Janela de atendimento nao encontrada.")));
    }

    @Transactional
    public JanelaAtendimentoResponse salvarJanela(
            Long id, JanelaAtendimentoRequest req, Long empresaId, Long filialId, String userLogin, HttpServletRequest http) {
        if (!req.horaFim().isAfter(req.horaInicio())) {
            throw new IllegalArgumentException("Hora final da janela deve ser posterior a hora inicial.");
        }
        String codigo = req.codigo().trim().toUpperCase(Locale.ROOT);
        LogisticaJanelaAtendimento entity = id == null
                ? new LogisticaJanelaAtendimento()
                : janelaRepository.findByIdLogisticaJanelaAtendimentoAndEmpresaIdAndFilialId(id, empresaId, filialId)
                        .orElseThrow(() -> new EntityNotFoundException("Janela de atendimento nao encontrada."));
        if ((id == null || !codigo.equalsIgnoreCase(entity.getCodigo()))
                && janelaRepository.existsByCodigoAndEmpresaIdAndFilialId(codigo, empresaId, filialId)) {
            throw new IllegalArgumentException("Ja existe janela com codigo " + codigo + ".");
        }
        entity.setEmpresaId(empresaId);
        entity.setFilialId(filialId);
        entity.setCodigo(codigo);
        entity.setNome(req.nome().trim());
        entity.setHoraInicio(req.horaInicio());
        entity.setHoraFim(req.horaFim());
        entity.setModalidade(req.modalidade() != null ? req.modalidade() : ModalidadeEntrega.ENTREGA_DOMICILIO);
        entity.setCapacidadePedidos(req.capacidadePedidos());
        entity.setCapacidadePesoKg(req.capacidadePesoKg().setScale(4, RoundingMode.HALF_UP));
        entity.setCapacidadeVolumeM3(req.capacidadeVolumeM3().setScale(6, RoundingMode.HALF_UP));
        if (req.ativo() != null) {
            entity.setAtivo(req.ativo());
        }
        if (id == null) {
            entity.setCriadoPor(userLogin);
        }
        LogisticaJanelaAtendimento saved = janelaRepository.save(entity);
        tenantSupport.audit("LOGISTICA_JANELA_SALVA", "LogisticaJanelaAtendimento",
                saved.getIdLogisticaJanelaAtendimento(), null, "codigo=" + saved.getCodigo(),
                http, "Cadastro/atualizacao de janela de atendimento.");
        return JanelaAtendimentoResponse.from(saved);
    }

    @Transactional
    public JanelaAtendimentoResponse desativarJanela(Long id, Long empresaId, Long filialId, HttpServletRequest http) {
        LogisticaJanelaAtendimento entity = janelaRepository
                .findByIdLogisticaJanelaAtendimentoAndEmpresaIdAndFilialId(id, empresaId, filialId)
                .orElseThrow(() -> new EntityNotFoundException("Janela de atendimento nao encontrada."));
        entity.setAtivo(false);
        LogisticaJanelaAtendimento saved = janelaRepository.save(entity);
        tenantSupport.audit("LOGISTICA_JANELA_DESATIVADA", "LogisticaJanelaAtendimento", id, null, "ativo=false",
                http, "Desativacao de janela de atendimento.");
        return JanelaAtendimentoResponse.from(saved);
    }

    // --- Bloqueios de Calendario ---
    @Transactional(readOnly = true)
    public PageResponse<BloqueioCalendarioResponse> listarBloqueios(
            LocalDate inicio, LocalDate fim, Boolean ativo, Long empresaId, Long filialId, Pageable pageable) {
        Specification<LogisticaBloqueioCalendario> spec = TenantSpecificationUtils.combine(
                TenantSpecificationUtils.byTenant(empresaId, filialId),
                ativoSpec(ativo),
                TenantSpecificationUtils.dateBetween("dataBloqueio", inicio, fim));
        return PageResponse.from(bloqueioRepository.findAll(spec, pageable), BloqueioCalendarioResponse::from);
    }

    @Transactional
    public BloqueioCalendarioResponse criarBloqueio(
            BloqueioCalendarioRequest req, Long empresaId, Long filialId, String userLogin, HttpServletRequest http) {
        return salvarBloqueio(null, req, empresaId, filialId, userLogin, http);
    }

    @Transactional
    public BloqueioCalendarioResponse salvarBloqueio(
            Long id, BloqueioCalendarioRequest req, Long empresaId, Long filialId, String userLogin, HttpServletRequest http) {
        if (req.janelaId() != null) {
            janelaRepository.findByIdLogisticaJanelaAtendimentoAndEmpresaIdAndFilialId(req.janelaId(), empresaId, filialId)
                    .orElseThrow(() -> new IllegalArgumentException("Janela informada nao encontrada."));
        }
        if (req.regiaoId() != null) {
            regiaoRepository.findByIdLogisticaRegiaoEntregaAndEmpresaIdAndFilialId(req.regiaoId(), empresaId, filialId)
                    .orElseThrow(() -> new IllegalArgumentException("Regiao informada nao encontrada."));
        }
        LogisticaBloqueioCalendario entity = id == null
                ? new LogisticaBloqueioCalendario()
                : bloqueioRepository.findByIdLogisticaBloqueioCalendarioAndEmpresaIdAndFilialId(id, empresaId, filialId)
                        .orElseThrow(() -> new EntityNotFoundException("Bloqueio de calendario nao encontrado."));
        entity.setEmpresaId(empresaId);
        entity.setFilialId(filialId);
        entity.setDataBloqueio(req.dataBloqueio());
        entity.setJanelaId(req.janelaId());
        entity.setRegiaoId(req.regiaoId());
        entity.setMotivo(req.motivo().trim());
        entity.setTipoBloqueio(defaultStr(req.tipoBloqueio(), "FERIADO").toUpperCase(Locale.ROOT));
        if (id == null) {
            entity.setCriadoPor(userLogin);
        }
        LogisticaBloqueioCalendario saved = bloqueioRepository.save(entity);
        tenantSupport.audit(id == null ? "LOGISTICA_BLOQUEIO_CRIADO" : "LOGISTICA_BLOQUEIO_ATUALIZADO",
                "LogisticaBloqueioCalendario", saved.getIdLogisticaBloqueioCalendario(), null,
                "data=" + saved.getDataBloqueio(), http, "Bloqueio de calendario logistico.");
        return BloqueioCalendarioResponse.from(saved);
    }

    @Transactional
    public void removerBloqueio(Long id, Long empresaId, Long filialId, HttpServletRequest http) {
        LogisticaBloqueioCalendario entity = bloqueioRepository
                .findByIdLogisticaBloqueioCalendarioAndEmpresaIdAndFilialId(id, empresaId, filialId)
                .orElseThrow(() -> new EntityNotFoundException("Bloqueio de calendario nao encontrado."));
        entity.setAtivo(false);
        bloqueioRepository.save(entity);
        tenantSupport.audit("LOGISTICA_BLOQUEIO_REMOVIDO", "LogisticaBloqueioCalendario", id,
                null, "ativo=false", http, "Desativacao de bloqueio de calendario.");
    }

    // --- Motivos de Ocorrencia ---
    @Transactional(readOnly = true)
    public PageResponse<MotivoOcorrenciaResponse> listarMotivos(
            String q, Boolean ativo, Long empresaId, Long filialId, Pageable pageable) {
        Specification<LogisticaMotivoOcorrencia> spec = TenantSpecificationUtils.combine(
                TenantSpecificationUtils.byTenant(empresaId, filialId),
                ativoSpec(ativo),
                TenantSpecificationUtils.textSearch(q, "codigo", "descricao", "categoria"));
        return PageResponse.from(motivoRepository.findAll(spec, pageable), MotivoOcorrenciaResponse::from);
    }

    @Transactional(readOnly = true)
    public MotivoOcorrenciaResponse obterMotivo(Long id, Long empresaId, Long filialId) {
        return MotivoOcorrenciaResponse.from(motivoRepository
                .findByIdLogisticaMotivoOcorrenciaAndEmpresaIdAndFilialId(id, empresaId, filialId)
                .orElseThrow(() -> new EntityNotFoundException("Motivo de ocorrencia nao encontrado.")));
    }

    @Transactional
    public MotivoOcorrenciaResponse salvarMotivo(
            Long id, MotivoOcorrenciaRequest req, Long empresaId, Long filialId, String userLogin, HttpServletRequest http) {
        String codigo = req.codigo().trim().toUpperCase(Locale.ROOT);
        LogisticaMotivoOcorrencia entity = id == null
                ? new LogisticaMotivoOcorrencia()
                : motivoRepository.findByIdLogisticaMotivoOcorrenciaAndEmpresaIdAndFilialId(id, empresaId, filialId)
                        .orElseThrow(() -> new EntityNotFoundException("Motivo de ocorrencia nao encontrado."));
        if ((id == null || !codigo.equalsIgnoreCase(entity.getCodigo()))
                && motivoRepository.existsByCodigoAndEmpresaIdAndFilialId(codigo, empresaId, filialId)) {
            throw new IllegalArgumentException("Ja existe motivo com codigo " + codigo + ".");
        }
        entity.setEmpresaId(empresaId);
        entity.setFilialId(filialId);
        entity.setCodigo(codigo);
        entity.setDescricao(req.descricao().trim());
        entity.setCategoria(defaultStr(req.categoria(), "ENTREGA").toUpperCase(Locale.ROOT));
        if (req.exigeFoto() != null) entity.setExigeFoto(req.exigeFoto());
        if (req.permiteReagendamento() != null) entity.setPermiteReagendamento(req.permiteReagendamento());
        if (req.geraEstornoEstoque() != null) entity.setGeraEstornoEstoque(req.geraEstornoEstoque());
        if (req.ativo() != null) entity.setAtivo(req.ativo());
        if (id == null) entity.setCriadoPor(userLogin);
        LogisticaMotivoOcorrencia saved = motivoRepository.save(entity);
        tenantSupport.audit("LOGISTICA_MOTIVO_OCORRENCIA_SALVO", "LogisticaMotivoOcorrencia",
                saved.getIdLogisticaMotivoOcorrencia(), null, "codigo=" + saved.getCodigo(),
                http, "Cadastro/atualizacao de motivo de ocorrencia.");
        return MotivoOcorrenciaResponse.from(saved);
    }

    @Transactional
    public MotivoOcorrenciaResponse desativarMotivo(Long id, Long empresaId, Long filialId, HttpServletRequest http) {
        LogisticaMotivoOcorrencia entity = motivoRepository
                .findByIdLogisticaMotivoOcorrenciaAndEmpresaIdAndFilialId(id, empresaId, filialId)
                .orElseThrow(() -> new EntityNotFoundException("Motivo de ocorrencia nao encontrado."));
        entity.setAtivo(false);
        LogisticaMotivoOcorrencia saved = motivoRepository.save(entity);
        tenantSupport.audit("LOGISTICA_MOTIVO_OCORRENCIA_DESATIVADO", "LogisticaMotivoOcorrencia", id, null,
                "ativo=false", http, "Desativacao de motivo de ocorrencia.");
        return MotivoOcorrenciaResponse.from(saved);
    }

    private void validarUsuarioNoTenant(Long usuarioId, Long empresaId, Long filialId) {
        if (usuarioId == null) {
            return;
        }
        usuarioRepository.findByIdUsuarioAndEmpresaIdAndFilialId(usuarioId, empresaId, filialId)
                .orElseThrow(() -> new IllegalArgumentException(
                        "Usuario #" + usuarioId + " nao encontrado no escopo da empresa/filial."));
    }

    private <T> Specification<T> ativoSpec(Boolean ativo) {
        if (ativo == null) {
            return null;
        }
        return (root, query, cb) -> cb.equal(root.get("ativo"), ativo);
    }

    private BigDecimal nvl(BigDecimal v) {
        return v == null ? BigDecimal.ZERO : v;
    }

    private String trimOrNull(String v) {
        return v == null || v.isBlank() ? null : v.trim();
    }

    private String defaultStr(String v, String fallback) {
        return v == null || v.isBlank() ? fallback : v.trim();
    }
}
