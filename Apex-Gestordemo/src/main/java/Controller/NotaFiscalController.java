package Controller;

import DTO.NfeXmlEfetivacaoRequestDTO;
import DTO.NfeXmlPreviewResponseDTO;
import DTO.NfeXmlRawRequestDTO;
import DTO.NotaFiscalEntradaRequestDTO;
import DTO.NotaFiscalEntradaResponseDTO;
import DTO.ProdutoFornecedorResponseDTO;
import Model.Fornecedor;
import Model.ItemNotaFiscal;
import Model.NotaFiscalEntrada;
import Model.Produto;
import Service.AuthorizationService;
import Service.NfeImportacaoService;
import Service.NotaFiscalService;
import Service.TenantScopeService;
import com.Apex.Apex_Gestordemo.security.ApexPermission;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/nfs")
public class NotaFiscalController {
    @Autowired private NotaFiscalService service;
    @Autowired private NfeImportacaoService nfeImportacaoService;
    @Autowired private AuthorizationService auth;
    @Autowired private TenantScopeService tenant;

    @GetMapping("/entrada")
    public List<NotaFiscalEntradaResponseDTO> listar(HttpServletRequest r) {
        auth.require(r, ApexPermission.STOCK_CHANGE, "NotaFiscal", "listar notas de entrada");
        return service.listar(tenant.empresaId(r), tenant.filialId(r)).stream().map(this::toResponse).toList();
    }

    @GetMapping("/entrada/{id}")
    public ResponseEntity<NotaFiscalEntradaResponseDTO> buscarPorId(@PathVariable Long id, HttpServletRequest r) {
        auth.require(r, ApexPermission.STOCK_CHANGE, "NotaFiscal", "consultar nota de entrada");
        return service.buscarPorId(id, tenant.empresaId(r), tenant.filialId(r))
                .map(n -> ResponseEntity.ok(toResponse(n)))
                .orElse(ResponseEntity.notFound().build());
    }

    @GetMapping("/de-para")
    public List<ProdutoFornecedorResponseDTO> listarDePara(HttpServletRequest r) {
        auth.require(r, ApexPermission.STOCK_CHANGE, "NotaFiscal", "listar vinculos de-para");
        return nfeImportacaoService.listarDePara(tenant.empresaId(r), tenant.filialId(r));
    }

    @PostMapping("/entrada")
    public ResponseEntity<NotaFiscalEntradaResponseDTO> entrada(
            @Valid @RequestBody NotaFiscalEntradaRequestDTO b,
            HttpServletRequest r,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {
        auth.require(r, ApexPermission.STOCK_CHANGE, "NotaFiscal", "dar entrada de estoque");
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(toResponse(service.darEntrada(from(b), tenant.empresaId(r), tenant.filialId(r), r, idempotencyKey)));
    }

    @PostMapping(value = "/xml/pre-analisar", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public NfeXmlPreviewResponseDTO preAnalisarUpload(
            @RequestPart("file") MultipartFile file,
            HttpServletRequest r) throws IOException {
        auth.require(r, ApexPermission.STOCK_CHANGE, "NotaFiscal", "pre-analisar XML NF-e");
        if (file == null || file.isEmpty()) {
            throw new IllegalArgumentException("Arquivo XML da NF-e obrigatorio.");
        }
        if (file.getSize() > NfeImportacaoService.MAX_XML_BYTES) {
            throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE,
                    "Arquivo XML excede o limite de 2 MB.");
        }
        String xml = new String(file.getBytes(), StandardCharsets.UTF_8);
        NfeImportacaoService.validarXmlSeguro(xml);
        return nfeImportacaoService.preAnalisar(xml, tenant.empresaId(r), tenant.filialId(r), r);
    }

    @PostMapping(value = "/xml/pre-analisar", consumes = MediaType.APPLICATION_JSON_VALUE)
    public NfeXmlPreviewResponseDTO preAnalisarJson(
            @Valid @RequestBody NfeXmlRawRequestDTO body,
            HttpServletRequest r) {
        auth.require(r, ApexPermission.STOCK_CHANGE, "NotaFiscal", "pre-analisar XML NF-e");
        NfeImportacaoService.validarXmlSeguro(body == null ? null : body.xml());
        return nfeImportacaoService.preAnalisar(body.xml(), tenant.empresaId(r), tenant.filialId(r), r);
    }

    @PostMapping("/xml/efetivar")
    public ResponseEntity<NotaFiscalEntradaResponseDTO> efetivarXml(
            @Valid @RequestBody NfeXmlEfetivacaoRequestDTO body,
            HttpServletRequest r,
            @RequestHeader(value = "Idempotency-Key", required = false) String idempotencyKey) {
        auth.require(r, ApexPermission.STOCK_CHANGE, "NotaFiscal", "efetivar entrada NF-e via XML");
        NotaFiscalEntrada salva = nfeImportacaoService.efetivar(
                body, tenant.empresaId(r), tenant.filialId(r), r, idempotencyKey);
        return ResponseEntity.status(HttpStatus.CREATED).body(toResponse(salva));
    }

    private NotaFiscalEntrada from(NotaFiscalEntradaRequestDTO b) {
        NotaFiscalEntrada n = new NotaFiscalEntrada();
        n.setNumero(b.numero());
        n.setSerie(b.serie());
        n.setDataEmissao(b.dataEmissao());
        Fornecedor f = new Fornecedor();
        f.setIdFornecedor(b.fornecedorId());
        n.setFornecedor(f);
        List<ItemNotaFiscal> itens = new ArrayList<>();
        for (var bi : b.itens()) {
            ItemNotaFiscal i = new ItemNotaFiscal();
            Produto p = new Produto();
            p.setIdProduto(bi.produtoId());
            i.setProduto(p);
            i.setQuantidade(bi.quantidade());
            i.setValorCustoUnitario(bi.valorCustoUnitario());
            itens.add(i);
        }
        n.setItens(itens);
        return n;
    }

    private NotaFiscalEntradaResponseDTO toResponse(NotaFiscalEntrada n) {
        return new NotaFiscalEntradaResponseDTO(
                n.getIdNfEntrada(),
                n.getNumero(),
                n.getSerie(),
                n.getFornecedor().getIdFornecedor(),
                n.getFornecedor().getRazaoSocial(),
                n.getDataEmissao(),
                n.getDataEntrada(),
                n.getValorTotal(),
                n.getEmpresaId(),
                n.getFilialId(),
                n.getItens() == null ? List.of() : n.getItens().stream().map(i ->
                        new NotaFiscalEntradaResponseDTO.ItemDTO(
                                i.getIdItemNf(),
                                i.getProduto().getIdProduto(),
                                i.getProduto().getDescricao(),
                                i.getQuantidade(),
                                i.getValorCustoUnitario(),
                                i.getCodigoFornecedor(),
                                i.getUnidadeComercial(),
                                i.getQuantidadeComercial(),
                                i.getFatorConversao(),
                                i.getQuantidadeEstoqueEfetivada(),
                                i.getCustoAquisicaoTotal(),
                                i.getCustoUnitarioEfetivo(),
                                i.getNivelReconhecimento())).toList(),
                n.getChaveAcesso(),
                n.getCnpjEmitente(),
                n.getCnpjDestinatario(),
                n.getNaturezaOperacao(),
                n.getValorProdutos(),
                n.getValorFrete(),
                n.getValorSeguro(),
                n.getValorDesconto(),
                n.getOutrasDespesas(),
                n.getValorIpi(),
                n.getValorIcmsSt(),
                n.getStatusImportacao(),
                n.isSefazVerificada(),
                n.getUsuarioImportacao(),
                n.getUsuarioEfetivacao());
    }
}
