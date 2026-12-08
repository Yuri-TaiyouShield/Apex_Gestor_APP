package DTO;

import java.math.BigDecimal;
import java.util.List;

public record OrcamentoOpcoesResponseDTO(
        List<OrcamentoFilialOpcaoDTO> filiais,
        List<PlanoContasResponseDTO> planoContas,
        List<CentroCustoResponseDTO> centrosCusto,
        ParametroInteligenciaAdministrativaDTO parametrosInteligencia,
        BigDecimal alcadaGerenteMaximo,
        boolean exigirAprovadorDistinto,
        boolean permitirExcecaoUnipessoal,
        boolean autoaprovacaoPermitidaParaUsuarioAtual,
        List<String> competenciasEncerradas) {
}
