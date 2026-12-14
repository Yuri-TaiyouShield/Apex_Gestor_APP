package DTO;

import Model.Endereco;
import java.math.BigDecimal;

public record EnderecoResumoDTO(
        Long idEndereco,
        String estado,
        String cidade,
        String cep,
        String bairro,
        String logradouro,
        String uf,
        String numero,
        String complemento,
        String referencia,
        String instrucoesAcesso,
        Long regiaoEntregaId,
        Boolean padraoEntrega,
        BigDecimal latitude,
        BigDecimal longitude) {

    public EnderecoResumoDTO(
            Long idEndereco,
            String estado,
            String cidade,
            String cep,
            String bairro,
            String logradouro,
            String uf,
            String numero,
            String complemento) {
        this(idEndereco, estado, cidade, cep, bairro, logradouro, uf, numero, complemento,
                null, null, null, Boolean.FALSE, null, null);
    }

    public static EnderecoResumoDTO from(Endereco endereco) {
        if (endereco == null) {
            return null;
        }
        return new EnderecoResumoDTO(
                endereco.getIdEndereco(),
                endereco.getEstado(),
                endereco.getCidade(),
                endereco.getCep(),
                endereco.getBairro(),
                endereco.getLogradouro(),
                endereco.getUf(),
                endereco.getNumero(),
                endereco.getComplemento(),
                endereco.getReferencia(),
                endereco.getInstrucoesAcesso(),
                endereco.getRegiaoEntregaId(),
                endereco.isPadraoEntrega(),
                endereco.getLatitude(),
                endereco.getLongitude());
    }

    public Endereco toEntity() {
        Endereco endereco = new Endereco();
        endereco.setIdEndereco(idEndereco);
        endereco.setEstado(estado);
        endereco.setCidade(cidade);
        endereco.setCep(cep);
        endereco.setBairro(bairro);
        endereco.setLogradouro(logradouro);
        endereco.setUf(uf);
        endereco.setNumero(numero);
        endereco.setComplemento(complemento);
        endereco.setReferencia(referencia);
        endereco.setInstrucoesAcesso(instrucoesAcesso);
        endereco.setRegiaoEntregaId(regiaoEntregaId);
        endereco.setPadraoEntrega(Boolean.TRUE.equals(padraoEntrega));
        endereco.setLatitude(latitude);
        endereco.setLongitude(longitude);
        return endereco;
    }
}
