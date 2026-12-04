package Service;

import DTO.FilialRequestDTO;
import DTO.FilialResponseDTO;
import Model.Empresa;
import Model.Filial;
import Repository.EmpresaRepository;
import Repository.FilialRepository;
import jakarta.persistence.EntityNotFoundException;
import jakarta.servlet.http.HttpServletRequest;
import java.util.List;
import java.util.Objects;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class FilialService {

    private final FilialRepository filialRepository;
    private final EmpresaRepository empresaRepository;
    private final FilialAccessGuardService filialAccessGuardService;
    private final PrivacyGuardService privacyGuardService;
    private final AuditTrailService auditTrailService;

    @Autowired
    public FilialService(
            FilialRepository filialRepository,
            EmpresaRepository empresaRepository,
            FilialAccessGuardService filialAccessGuardService,
            PrivacyGuardService privacyGuardService,
            AuditTrailService auditTrailService) {
        this.filialRepository = filialRepository;
        this.empresaRepository = empresaRepository;
        this.filialAccessGuardService = filialAccessGuardService;
        this.privacyGuardService = privacyGuardService;
        this.auditTrailService = auditTrailService;
    }

    @Transactional(readOnly = true)
    public List<FilialResponseDTO> listarAutorizadas(HttpServletRequest request, Long empresaId, Long currentFilialId) {
        return filialAccessGuardService.listarFiliaisAutorizadas(request, empresaId, currentFilialId).stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<FilialResponseDTO> listarTodasDaEmpresa(Long empresaId) {
        return filialRepository.findByEmpresaIdEmpresaAndDeletedAtIsNullOrderByIdFilialAsc(empresaId).stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional
    public FilialResponseDTO criar(FilialRequestDTO body, Long empresaId, HttpServletRequest request) {
        Empresa empresa = empresaRepository.findById(empresaId)
                .orElseThrow(() -> new EntityNotFoundException("Empresa ativa nao encontrada."));
        String cnpj = normalizarCnpjObrigatorio(body.cnpj());
        String codigo = body.codigo().trim().toUpperCase();
        if (filialRepository.findByEmpresaIdEmpresaAndCnpj(empresaId, cnpj).isPresent()) {
            throw new IllegalArgumentException("Ja existe filial cadastrada com este CNPJ nesta empresa.");
        }
        if (filialRepository.findByEmpresaIdEmpresaAndCodigo(empresaId, codigo).isPresent()) {
            throw new IllegalArgumentException("Ja existe filial cadastrada com este codigo nesta empresa.");
        }
        Filial filial = new Filial();
        filial.setEmpresa(empresa);
        filial.setNome(body.nome().trim());
        filial.setCodigo(codigo);
        filial.setCnpj(cnpj);
        filial.setRazaoSocial(blankToNull(body.razaoSocial()));
        filial.setNomeFantasia(blankToNull(body.nomeFantasia()));
        filial.setInscricaoEstadual(blankToNull(body.inscricaoEstadual()));
        filial.setMatriz(Boolean.TRUE.equals(body.matriz()));
        filial.setStatus(body.status() == null ? 1 : body.status());
        Filial salva = filialRepository.save(filial);
        auditTrailService.registrarPrivacidade("FILIAL_CRIADA", "Filial", salva.getIdFilial(), "MultiFilial",
                null, "codigo=" + salva.getCodigo() + ";cnpj=" + salva.getCnpj(), request,
                "Criacao de filial com CNPJ proprio.");
        return toResponse(salva);
    }

    @Transactional
    public FilialResponseDTO atualizar(Long id, FilialRequestDTO body, Long empresaId, HttpServletRequest request) {
        Filial filial = filialRepository.findByIdFilialAndEmpresaIdEmpresa(id, empresaId)
                .filter(f -> f.getDeletedAt() == null)
                .orElseThrow(() -> new EntityNotFoundException("Filial nao encontrada na empresa."));
        String cnpj = normalizarCnpjObrigatorio(body.cnpj());
        String codigo = body.codigo().trim().toUpperCase();
        filialRepository.findByEmpresaIdEmpresaAndCnpj(empresaId, cnpj)
                .filter(outro -> !Objects.equals(outro.getIdFilial(), id))
                .ifPresent(outro -> {
                    throw new IllegalArgumentException("CNPJ ja vinculado a outra filial desta empresa.");
                });
        filialRepository.findByEmpresaIdEmpresaAndCodigo(empresaId, codigo)
                .filter(outro -> !Objects.equals(outro.getIdFilial(), id))
                .ifPresent(outro -> {
                    throw new IllegalArgumentException("Codigo ja vinculado a outra filial desta empresa.");
                });
        String anterior = "codigo=" + filial.getCodigo() + ";cnpj=" + filial.getCnpj() + ";status=" + filial.getStatus();
        filial.setNome(body.nome().trim());
        filial.setCodigo(codigo);
        filial.setCnpj(cnpj);
        filial.setRazaoSocial(blankToNull(body.razaoSocial()));
        filial.setNomeFantasia(blankToNull(body.nomeFantasia()));
        filial.setInscricaoEstadual(blankToNull(body.inscricaoEstadual()));
        filial.setMatriz(Boolean.TRUE.equals(body.matriz()));
        if (body.status() != null) {
            filial.setStatus(body.status());
        }
        Filial salva = filialRepository.save(filial);
        auditTrailService.registrarPrivacidade("FILIAL_ATUALIZADA", "Filial", salva.getIdFilial(), "MultiFilial",
                anterior, "codigo=" + salva.getCodigo() + ";cnpj=" + salva.getCnpj() + ";status=" + salva.getStatus(),
                request, "Atualizacao de dados cadastrais e CNPJ da filial.");
        return toResponse(salva);
    }

    public FilialResponseDTO toResponse(Filial f) {
        return new FilialResponseDTO(
                f.getIdFilial(),
                f.getEmpresa() == null ? null : f.getEmpresa().getIdEmpresa(),
                f.getNome(),
                f.getCodigo(),
                f.getCnpj(),
                f.getRazaoSocial(),
                f.getNomeFantasia(),
                f.getInscricaoEstadual(),
                f.isMatriz(),
                f.getStatus(),
                f.getCriadoEm());
    }

    private String normalizarCnpjObrigatorio(String raw) {
        String digits = privacyGuardService.normalizeDocument(raw);
        if (digits.length() != 14) {
            throw new IllegalArgumentException("CNPJ da filial deve conter exatamente 14 digitos.");
        }
        return digits;
    }

    private String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }
}
