package com.Apex.Apex_Gestordemo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import Model.Empresa;
import Model.Filial;
import Model.Perfil;
import Model.Usuario;
import Repository.*;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.annotation.Profile;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.security.crypto.password.PasswordEncoder;

@ExtendWith(MockitoExtension.class)
class HomologacaoDataSeederTests {

    @Mock private EmpresaRepository empresaRepository;
    @Mock private FilialRepository filialRepository;
    @Mock private PerfilRepository perfilRepository;
    @Mock private UsuarioRepository usuarioRepository;
    @Mock private ClienteRepository clienteRepository;
    @Mock private FornecedorRepository fornecedorRepository;
    @Mock private CategoriaRepository categoriaRepository;
    @Mock private GrupoProdutoRepository grupoProdutoRepository;
    @Mock private FormaPagamentoRepository formaPagamentoRepository;
    @Mock private CondicaoPagamentoRepository condicaoPagamentoRepository;
    @Mock private ProdutoRepository produtoRepository;
    @Mock private MetaVendedorRepository metaVendedorRepository;
    @Mock private ContaPagarRepository contaPagarRepository;
    @Mock private PasswordEncoder passwordEncoder;

    @Test
    void perfilApenasLocalEDevEFalhaRapidoEmProducao() {
        Profile profileAnnotation = HomologacaoDataSeeder.class.getAnnotation(Profile.class);
        assertThat(profileAnnotation).isNotNull();
        assertThat(profileAnnotation.value()).containsExactlyInAnyOrder("local", "dev");

        MockEnvironment prodEnv = new MockEnvironment();
        prodEnv.setActiveProfiles("prod");
        HomologacaoDataSeeder seeder = new HomologacaoDataSeeder(
                empresaRepository,
                filialRepository,
                perfilRepository,
                usuarioRepository,
                clienteRepository,
                fornecedorRepository,
                categoriaRepository,
                grupoProdutoRepository,
                formaPagamentoRepository,
                condicaoPagamentoRepository,
                produtoRepository,
                metaVendedorRepository,
                contaPagarRepository,
                passwordEncoder,
                prodEnv);

        assertThatThrownBy(() -> seeder.run(null))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("prod");
    }

    @Test
    void mantemApenasSysadminComSenhaApexMaiusculaERemoveDemaisUsuarios() {
        MockEnvironment localEnv = new MockEnvironment();
        localEnv.setActiveProfiles("local");

        Empresa empresa = new Empresa();
        empresa.setIdEmpresa(1L);
        Filial filial = new Filial();
        filial.setIdFilial(1L);
        Perfil perfilSysadmin = new Perfil();
        perfilSysadmin.setNome("SYSADMIN");

        Usuario sysadminExistente = new Usuario();
        sysadminExistente.setIdUsuario(1L);
        sysadminExistente.setLogin("sysadmin");
        sysadminExistente.setSenha("$2a$10$hash-antigo");
        sysadminExistente.setStatus(0);
        sysadminExistente.setPerfil(perfilSysadmin);
        sysadminExistente.setEmpresaId(1L);
        sysadminExistente.setFilialId(1L);

        Usuario outroUsuario = new Usuario();
        outroUsuario.setIdUsuario(2L);
        outroUsuario.setLogin("v5_dono");

        FornecedorRepository fornecedorRepo = fornecedorRepository;
        when(empresaRepository.findByCnpj(HomologacaoDataSeeder.EMPRESA_CNPJ)).thenReturn(Optional.of(empresa));
        when(filialRepository.findByEmpresaIdEmpresaAndCodigo(1L, HomologacaoDataSeeder.FILIAL_CODIGO))
                .thenReturn(Optional.of(filial));
        when(perfilRepository.findByNome(anyString())).thenReturn(Optional.of(perfilSysadmin));
        when(usuarioRepository.findByLogin("sysadmin")).thenReturn(Optional.of(sysadminExistente));
        when(usuarioRepository.findAll()).thenReturn(List.of(sysadminExistente, outroUsuario));
        when(passwordEncoder.matches("Apex@2000", "$2a$10$hash-antigo")).thenReturn(false);
        when(passwordEncoder.encode("Apex@2000")).thenReturn("$2a$10$hash-apex-2000");
        when(usuarioRepository.save(sysadminExistente)).thenReturn(sysadminExistente);
        when(categoriaRepository.findVisibleToTenant(1L, 1L)).thenReturn(List.of());
        when(categoriaRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        when(grupoProdutoRepository.findVisibleToTenant(1L, 1L)).thenReturn(List.of());
        when(fornecedorRepo.findByCnpjAndEmpresaIdAndFilialId(anyString(), any(), any()))
                .thenReturn(Optional.of(new Model.Fornecedor()));
        when(clienteRepository.findByCpfCnpjAndEmpresaIdAndFilialId(anyString(), any(), any()))
                .thenReturn(Optional.of(new Model.Cliente()));
        when(formaPagamentoRepository.findByNomeAndEmpresaIdAndFilialId(anyString(), any(), any()))
                .thenReturn(Optional.of(new Model.FormaPagamento()));
        when(condicaoPagamentoRepository.findByNomeAndEmpresaIdAndFilialId(anyString(), any(), any()))
                .thenReturn(Optional.of(new Model.CondicaoPagamento()));
        when(produtoRepository.findByCodigoBarrasAndEmpresaIdAndFilialId(anyString(), any(), any()))
                .thenReturn(Optional.of(new Model.Produto()));
        when(metaVendedorRepository.findFirstByUsuarioIdAndEmpresaIdAndFilialIdAndPeriodoInicioLessThanEqualAndPeriodoFimGreaterThanEqualOrderByPeriodoInicioDesc(
                any(), any(), any(), any(), any())).thenReturn(Optional.of(new Model.MetaVendedor()));
        when(contaPagarRepository.existsByDescricaoAndEmpresaIdAndFilialId(anyString(), any(), any()))
                .thenReturn(true);

        HomologacaoDataSeeder seeder = new HomologacaoDataSeeder(
                empresaRepository,
                filialRepository,
                perfilRepository,
                usuarioRepository,
                clienteRepository,
                fornecedorRepository,
                categoriaRepository,
                grupoProdutoRepository,
                formaPagamentoRepository,
                condicaoPagamentoRepository,
                produtoRepository,
                metaVendedorRepository,
                contaPagarRepository,
                passwordEncoder,
                localEnv);

        seeder.run(null);

        assertThat(HomologacaoDataSeeder.SYSADMIN_PASSWORD).isEqualTo("Apex@2000");
        assertThat(sysadminExistente.getSenha()).isEqualTo("$2a$10$hash-apex-2000");
        assertThat(sysadminExistente.getStatus()).isEqualTo(1);
        verify(passwordEncoder).encode("Apex@2000");
        verify(usuarioRepository).delete(outroUsuario);
        verify(usuarioRepository, never()).delete(sysadminExistente);
    }
}
