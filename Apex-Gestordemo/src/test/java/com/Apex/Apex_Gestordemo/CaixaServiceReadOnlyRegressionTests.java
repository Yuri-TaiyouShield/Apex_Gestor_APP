package com.Apex.Apex_Gestordemo;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import Model.CaixaStatus;
import Repository.CaixaSessaoRepository;
import Service.CaixaService;
import Service.PrivacyGuardService;
import jakarta.persistence.LockModeType;
import jakarta.servlet.http.HttpServletRequest;
import java.lang.reflect.Method;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.test.util.ReflectionTestUtils;

class CaixaServiceReadOnlyRegressionTests {

    @Test
    void statusAtualUsesNonLockingReadQueryForMySqlReadOnlyTransactions() throws Exception {
        Method readMethod = CaixaSessaoRepository.class.getMethod(
                "findTopByOperadorLoginAndEmpresaIdAndFilialIdAndStatusOrderByAbertoEmDesc",
                String.class, Long.class, Long.class, CaixaStatus.class);
        assertThat(readMethod.getAnnotation(Lock.class)).isNull();

        Method writeLockMethod = CaixaSessaoRepository.class.getMethod(
                "findFirstByOperadorLoginAndEmpresaIdAndFilialIdAndStatusOrderByAbertoEmDesc",
                String.class, Long.class, Long.class, CaixaStatus.class);
        Lock lockAnnotation = writeLockMethod.getAnnotation(Lock.class);
        assertThat(lockAnnotation).isNotNull();
        assertThat(lockAnnotation.value()).isEqualTo(LockModeType.PESSIMISTIC_WRITE);

        CaixaSessaoRepository repository = mock(CaixaSessaoRepository.class);
        PrivacyGuardService privacyGuardService = mock(PrivacyGuardService.class);
        HttpServletRequest request = mock(HttpServletRequest.class);

        when(privacyGuardService.currentUserLogin(request)).thenReturn("v5_caixa");
        when(privacyGuardService.currentEmpresaId(request)).thenReturn(1L);
        when(privacyGuardService.currentFilialId(request)).thenReturn(1L);
        when(repository.findTopByOperadorLoginAndEmpresaIdAndFilialIdAndStatusOrderByAbertoEmDesc(
                "v5_caixa", 1L, 1L, CaixaStatus.ABERTO)).thenReturn(Optional.empty());

        CaixaService service = new CaixaService();
        ReflectionTestUtils.setField(service, "caixaSessaoRepository", repository);
        ReflectionTestUtils.setField(service, "privacyGuardService", privacyGuardService);

        assertThat(service.statusAtual(request)).isNull();

        verify(repository).findTopByOperadorLoginAndEmpresaIdAndFilialIdAndStatusOrderByAbertoEmDesc(
                "v5_caixa", 1L, 1L, CaixaStatus.ABERTO);
        verify(repository, never()).findFirstByOperadorLoginAndEmpresaIdAndFilialIdAndStatusOrderByAbertoEmDesc(
                "v5_caixa", 1L, 1L, CaixaStatus.ABERTO);
    }
}
