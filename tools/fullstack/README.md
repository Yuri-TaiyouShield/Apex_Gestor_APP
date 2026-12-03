# Apex Gestor - Pacote Integrado Full-Stack

Este diretório atua como wrapper operacional sobre a definição unificada da raiz do repositório ([compose.yaml](../../compose.yaml) + [compose.dev.yaml](../../compose.dev.yaml) com `--profile full`).

```text
Web / Desktop / Android
          | HTTP/HTTPS + REST/JSON
          v
Nginx Web (:4200 / :4201) -> Spring Boot API (:8080)
                                    | JDBC + Flyway/JPA
                                    v
                              MySQL 8.4 (:2705)
```

## Subir o ambiente local

Pré-requisitos:
- Docker Engine/Desktop ativo (no Windows, inicie o Docker Desktop antes de rodar este script).
- Arquivo `.env` na raiz do repositório preenchido a partir de `.env.example` (com `DB_PASSWORD` e `APEX_JWT_SECRET` definidos, sem segredos commitados).

A API sobe com `APEX_SECURITY_REQUIRE_AUTH=true` e `JPA_DDL_AUTO=validate` por padrão (fail-closed). As imagens web são servidas pelo Nginx usando mesma origem (`/api` e `/actuator/health`) compatível com `connect-src 'self'`.

```powershell
.\start-stack.ps1
Invoke-RestMethod http://127.0.0.1:8080/actuator/health
```

Para parar preservando o volume `apex_mysql_dev_data`:

```powershell
.\stop-stack.ps1
```

Endereços padrão (`dev`):

- Web Staff: `http://127.0.0.1:4200`
- Web Client: `http://127.0.0.1:4201`
- API/health: `http://127.0.0.1:8080/actuator/health`
- MySQL para ferramentas locais: `127.0.0.1:2705`, banco conforme `.env` (`DB_NAME=apex_db`, usuário app containerizado não-root `apex_app`).

## Android Emulator & Desktop

- Emulador Android detecta automaticamente `http://10.0.2.2:8080`.
- Desktop Electron usa `http://127.0.0.1:8080` por padrão e aceita `--api-url https://seu-dominio`.

## HTTPS e produção

Use [compose.yaml](../../compose.yaml) combinado com [compose.prod.yaml](../../compose.prod.yaml), colocando terminação TLS (HSTS) na camada externa (Nginx/Caddy/gateway). Caso o terminador TLS externo filtre `X-Forwarded-Proto` e o repasse com segurança, defina `APEX_TRUST_X_FORWARDED_PROTO=true`. Defina `APEX_CORS_ALLOWED_ORIGINS` explícito para os domínios HTTPS oficiais (sem wildcard `*` ou `http://localhost*`) e mantenha o banco isolado na rede interna `apex_internal`.
