package com.apexgestor.security;

import Controller.LicenseController;
import DTO.LicenseValidationResponseDTO;
import java.util.List;
import org.springframework.core.MethodParameter;
import org.springframework.http.MediaType;
import org.springframework.http.converter.HttpMessageConverter;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyAdvice;

/**
 * Redacta metadados internos de plano/tenant em respostas invalidas do endpoint publico de licenca.
 */
@RestControllerAdvice(assignableTypes = LicenseController.class)
public class LicenseResponseSanitizerAdvice implements ResponseBodyAdvice<Object> {

    @Override
    public boolean supports(MethodParameter returnType, Class<? extends HttpMessageConverter<?>> converterType) {
        return true;
    }

    @Override
    public Object beforeBodyWrite(
            Object body,
            MethodParameter returnType,
            MediaType selectedContentType,
            Class<? extends HttpMessageConverter<?>> selectedConverterType,
            ServerHttpRequest request,
            ServerHttpResponse response) {
        if (body instanceof LicenseValidationResponseDTO dto && !dto.valid() && !isPrivilegedCaller()) {
            return redactInvalid(dto);
        }
        return body;
    }

    public static LicenseValidationResponseDTO redactInvalid(LicenseValidationResponseDTO dto) {
        return new LicenseValidationResponseDTO(
                false,
                dto.status(),
                dto.message(),
                null,
                null,
                dto.deviceHash(),
                dto.appId(),
                null,
                List.of(),
                List.of(),
                null,
                null,
                null,
                List.of(),
                null,
                null,
                dto.degradedMode());
    }

    private boolean isPrivilegedCaller() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated()) {
            return false;
        }
        return auth.getAuthorities().stream()
                .map(a -> a.getAuthority())
                .anyMatch(role -> "ROLE_SYSADMIN".equals(role) || "ROLE_ADMIN_MASTER".equals(role));
    }
}
