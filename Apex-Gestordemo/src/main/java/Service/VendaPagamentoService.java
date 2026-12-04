package Service;

import Model.VendaPagamento;
import Repository.VendaPagamentoRepository;
import java.util.List;
import java.util.Optional;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class VendaPagamentoService {

    private final VendaPagamentoRepository pagamentoVendaRepository;

    @Autowired
    public VendaPagamentoService(VendaPagamentoRepository pagamentoVendaRepository) {
        this.pagamentoVendaRepository = pagamentoVendaRepository;
    }

    public List<VendaPagamento> listarTodos() {
        return pagamentoVendaRepository.findAll();
    }

    public Optional<VendaPagamento> buscarPorId(Long id) {
        return pagamentoVendaRepository.findById(id);
    }

    @Transactional(readOnly = true)
    public List<VendaPagamento> listarTodos(Long empresaId, Long filialId) {
        List<VendaPagamento> pagamentos = pagamentoVendaRepository.findByVendaEmpresaIdAndVendaFilialId(empresaId, filialId);
        pagamentos.forEach(this::initialize);
        return pagamentos;
    }

    @Transactional(readOnly = true)
    public Optional<VendaPagamento> buscarPorVendaEForma(Long vendaId, Long formaPagamentoId, Long empresaId, Long filialId) {
        Optional<VendaPagamento> pagamento = pagamentoVendaRepository
                .findFirstByVendaIdVendaAndFormaPagamentoIdFormaPagamentoAndVendaEmpresaIdAndVendaFilialIdOrderByOrdemAsc(
                        vendaId, formaPagamentoId, empresaId, filialId);
        pagamento.ifPresent(this::initialize);
        return pagamento;
    }

    private void initialize(VendaPagamento pagamento) {
        org.hibernate.Hibernate.initialize(pagamento.getVenda());
        org.hibernate.Hibernate.initialize(pagamento.getFormaPagamento());
    }
}
