package Service;

import DTO.RelatorioOperacionalDTO;
import Model.Cliente;
import Model.Fornecedor;
import Model.Produto;
import Model.Usuario;
import Model.Venda;
import Model.VendaStatus;
import Repository.ClienteRepository;
import Repository.FornecedorRepository;
import Repository.ProdutoRepository;
import Repository.UsuarioRepository;
import Repository.VendaRepository;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

@Service
public class RelatorioOperacionalService {

    private static final Set<VendaStatus> STATUS_VENDA_FINALIZADA = EnumSet.of(
            VendaStatus.PAGA,
            VendaStatus.FINALIZADA,
            VendaStatus.TROCA_PARCIAL,
            VendaStatus.TROCA_TOTAL,
            VendaStatus.DEVOLVIDA);

    private final ClienteRepository clienteRepository;
    private final ProdutoRepository produtoRepository;
    private final UsuarioRepository usuarioRepository;
    private final VendaRepository vendaRepository;
    private final FornecedorRepository fornecedorRepository;

    @Autowired
    public RelatorioOperacionalService(
            ClienteRepository clienteRepository,
            ProdutoRepository produtoRepository,
            UsuarioRepository usuarioRepository,
            VendaRepository vendaRepository,
            FornecedorRepository fornecedorRepository) {
        this.clienteRepository = clienteRepository;
        this.produtoRepository = produtoRepository;
        this.usuarioRepository = usuarioRepository;
        this.vendaRepository = vendaRepository;
        this.fornecedorRepository = fornecedorRepository;
    }

    public RelatorioOperacionalDTO clientes(Long empresaId, Long filialId) {
        List<Cliente> clientes = clienteRepository
                .findByEmpresaIdAndFilialIdAndAnonimizadoEmIsNullOrderByNomeRazaoAsc(empresaId, filialId);
        return simples("Clientes", clientes.size(), contarAtivosClientes(clientes), List.of());
    }

    public RelatorioOperacionalDTO estoque(Long empresaId, Long filialId) {
        List<Produto> produtos = produtoRepository.findByEmpresaIdAndFilialIdOrderByDescricaoAsc(empresaId, filialId);
        List<Produto> ativosList = produtos.stream().filter((produto) -> produto.getStatus() == 1).toList();
        long ativos = ativosList.size();
        long estoqueBaixo = ativosList.stream()
                .filter((produto) -> {
                    BigDecimal qtd = produto.getQuantidadeEstoque() != null ? produto.getQuantidadeEstoque() : BigDecimal.ZERO;
                    BigDecimal min = produto.getEstoqueMinimo() != null ? produto.getEstoqueMinimo() : BigDecimal.ZERO;
                    return qtd.compareTo(min) <= 0;
                })
                .count();
        BigDecimal valorEstoque = ativosList.stream()
                .map((produto) -> (produto.getCusto() != null ? produto.getCusto() : BigDecimal.ZERO)
                        .multiply(produto.getQuantidadeEstoque() != null ? produto.getQuantidadeEstoque() : BigDecimal.ZERO))
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        List<String> alertas = new ArrayList<>();
        if (estoqueBaixo > 0) {
            alertas.add(estoqueBaixo + " produtos abaixo do estoque minimo");
        }
        return new RelatorioOperacionalDTO("Estoque", produtos.size(), ativos, produtos.size() - ativos, valorEstoque, alertas);
    }

    public RelatorioOperacionalDTO funcionarios(Long empresaId, Long filialId) {
        List<Usuario> usuarios = usuarioRepository.findByEmpresaIdAndFilialIdOrderByNomeAsc(empresaId, filialId);
        long ativos = usuarios.stream().filter((usuario) -> usuario.getStatus() == 1).count();
        return new RelatorioOperacionalDTO("Funcionarios", usuarios.size(), ativos, usuarios.size() - ativos, BigDecimal.ZERO, List.of());
    }

    public RelatorioOperacionalDTO vendas(Long empresaId, Long filialId) {
        List<Venda> vendas = vendaRepository.findByEmpresaIdAndFilialIdOrderByDataVendaDesc(empresaId, filialId);
        List<Venda> finalizadas = vendas.stream()
                .filter(this::isVendaFinalizada)
                .toList();
        long ativas = finalizadas.size();
        BigDecimal total = finalizadas.stream()
                .map(Venda::getValorTotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        return new RelatorioOperacionalDTO("Vendas", vendas.size(), ativas, vendas.size() - ativas, total, List.of());
    }

    public RelatorioOperacionalDTO fornecedores(Long empresaId, Long filialId) {
        List<Fornecedor> fornecedores = fornecedorRepository
                .findByEmpresaIdAndFilialIdOrderByRazaoSocialAsc(empresaId, filialId);
        long ativos = fornecedores.stream().filter((fornecedor) -> fornecedor.getStatus() == 1).count();
        return new RelatorioOperacionalDTO("Fornecedores", fornecedores.size(), ativos, fornecedores.size() - ativos, BigDecimal.ZERO, List.of());
    }

    private boolean isVendaFinalizada(Venda venda) {
        return venda.getStatus() == 1
                && (venda.getStatusOperacional() == null
                        || STATUS_VENDA_FINALIZADA.contains(venda.getStatusOperacional()));
    }

    private RelatorioOperacionalDTO simples(String tipo, long total, long ativos, List<String> alertas) {
        return new RelatorioOperacionalDTO(tipo, total, ativos, total - ativos, BigDecimal.ZERO, alertas);
    }

    private long contarAtivosClientes(List<Cliente> clientes) {
        return clientes.stream().filter((cliente) -> cliente.getStatus() == 1).count();
    }
}
