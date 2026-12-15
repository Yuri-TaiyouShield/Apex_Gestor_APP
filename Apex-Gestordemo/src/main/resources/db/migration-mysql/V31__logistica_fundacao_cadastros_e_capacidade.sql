-- ============================================================================
-- V31: Fundacao Logistica (ADR-010) - Evolucao Venda/Produto/Endereco +
--      Parametros, Cadastros Base e Controle de Capacidade por Janela/Regiao
-- Dialeto: MySQL 8.4+ (InnoDB, utf8mb4_unicode_ci)
-- ============================================================================

DROP PROCEDURE IF EXISTS reconcile_v31_logistica_fundacao;
DELIMITER $$
CREATE PROCEDURE reconcile_v31_logistica_fundacao()
BEGIN
  -- 1. Evolucao de venda e venda_aud
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'venda' AND LOWER(column_name) = 'valor_frete') THEN
    ALTER TABLE venda ADD COLUMN valor_frete DECIMAL(15,2) NOT NULL DEFAULT 0.00;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'venda' AND LOWER(column_name) = 'tipo_entrega') THEN
    ALTER TABLE venda ADD COLUMN tipo_entrega VARCHAR(30) NULL;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'venda' AND LOWER(column_name) = 'endereco_entrega_id') THEN
    ALTER TABLE venda ADD COLUMN endereco_entrega_id BIGINT NULL;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.STATISTICS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'venda' AND index_name = 'idx_venda_endereco_entrega') THEN
    CREATE INDEX idx_venda_endereco_entrega ON venda (endereco_entrega_id);
  END IF;

  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'venda_aud' AND LOWER(column_name) = 'valor_frete') THEN
    ALTER TABLE venda_aud ADD COLUMN valor_frete DECIMAL(15,2);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'venda_aud' AND LOWER(column_name) = 'tipo_entrega') THEN
    ALTER TABLE venda_aud ADD COLUMN tipo_entrega VARCHAR(30);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'venda_aud' AND LOWER(column_name) = 'endereco_entrega_id') THEN
    ALTER TABLE venda_aud ADD COLUMN endereco_entrega_id BIGINT;
  END IF;

  -- 2. Evolucao de produto_venda e produto_venda_aud
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'produto_venda' AND LOWER(column_name) = 'modalidade_entrega') THEN
    ALTER TABLE produto_venda ADD COLUMN modalidade_entrega VARCHAR(30) NULL;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'produto_venda' AND LOWER(column_name) = 'qtd_retirada_imediata') THEN
    ALTER TABLE produto_venda ADD COLUMN qtd_retirada_imediata DECIMAL(15,4) NOT NULL DEFAULT 0.0000;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'produto_venda' AND LOWER(column_name) = 'qtd_retirada_expedicao') THEN
    ALTER TABLE produto_venda ADD COLUMN qtd_retirada_expedicao DECIMAL(15,4) NOT NULL DEFAULT 0.0000;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'produto_venda' AND LOWER(column_name) = 'qtd_entrega_domicilio') THEN
    ALTER TABLE produto_venda ADD COLUMN qtd_entrega_domicilio DECIMAL(15,4) NOT NULL DEFAULT 0.0000;
  END IF;

  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'produto_venda_aud' AND LOWER(column_name) = 'modalidade_entrega') THEN
    ALTER TABLE produto_venda_aud ADD COLUMN modalidade_entrega VARCHAR(30);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'produto_venda_aud' AND LOWER(column_name) = 'qtd_retirada_imediata') THEN
    ALTER TABLE produto_venda_aud ADD COLUMN qtd_retirada_imediata DECIMAL(15,4);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'produto_venda_aud' AND LOWER(column_name) = 'qtd_retirada_expedicao') THEN
    ALTER TABLE produto_venda_aud ADD COLUMN qtd_retirada_expedicao DECIMAL(15,4);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'produto_venda_aud' AND LOWER(column_name) = 'qtd_entrega_domicilio') THEN
    ALTER TABLE produto_venda_aud ADD COLUMN qtd_entrega_domicilio DECIMAL(15,4);
  END IF;

  -- 3. Evolucao de produtos e produtos_aud
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'produtos' AND LOWER(column_name) = 'peso_bruto_kg') THEN
    ALTER TABLE produtos ADD COLUMN peso_bruto_kg DECIMAL(12,4) NOT NULL DEFAULT 0.0000;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'produtos' AND LOWER(column_name) = 'peso_liquido_kg') THEN
    ALTER TABLE produtos ADD COLUMN peso_liquido_kg DECIMAL(12,4) NOT NULL DEFAULT 0.0000;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'produtos' AND LOWER(column_name) = 'volume_m3') THEN
    ALTER TABLE produtos ADD COLUMN volume_m3 DECIMAL(12,6) NOT NULL DEFAULT 0.000000;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'produtos' AND LOWER(column_name) = 'altura_cm') THEN
    ALTER TABLE produtos ADD COLUMN altura_cm DECIMAL(10,2) NOT NULL DEFAULT 0.00;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'produtos' AND LOWER(column_name) = 'largura_cm') THEN
    ALTER TABLE produtos ADD COLUMN largura_cm DECIMAL(10,2) NOT NULL DEFAULT 0.00;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'produtos' AND LOWER(column_name) = 'comprimento_cm') THEN
    ALTER TABLE produtos ADD COLUMN comprimento_cm DECIMAL(10,2) NOT NULL DEFAULT 0.00;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'produtos' AND LOWER(column_name) = 'fragil') THEN
    ALTER TABLE produtos ADD COLUMN fragil BOOLEAN NOT NULL DEFAULT FALSE;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'produtos' AND LOWER(column_name) = 'exige_expedicao') THEN
    ALTER TABLE produtos ADD COLUMN exige_expedicao BOOLEAN NOT NULL DEFAULT FALSE;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'produtos' AND LOWER(column_name) = 'disponivel_area_venda') THEN
    ALTER TABLE produtos ADD COLUMN disponivel_area_venda BOOLEAN NOT NULL DEFAULT TRUE;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'produtos' AND LOWER(column_name) = 'controla_lote') THEN
    ALTER TABLE produtos ADD COLUMN controla_lote BOOLEAN NOT NULL DEFAULT FALSE;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'produtos' AND LOWER(column_name) = 'controla_serie') THEN
    ALTER TABLE produtos ADD COLUMN controla_serie BOOLEAN NOT NULL DEFAULT FALSE;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'produtos' AND LOWER(column_name) = 'exige_validade') THEN
    ALTER TABLE produtos ADD COLUMN exige_validade BOOLEAN NOT NULL DEFAULT FALSE;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'produtos' AND LOWER(column_name) = 'cuidados_especiais') THEN
    ALTER TABLE produtos ADD COLUMN cuidados_especiais VARCHAR(255) NULL;
  END IF;

  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'produtos_aud' AND LOWER(column_name) = 'peso_bruto_kg') THEN
    ALTER TABLE produtos_aud ADD COLUMN peso_bruto_kg DECIMAL(12,4);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'produtos_aud' AND LOWER(column_name) = 'peso_liquido_kg') THEN
    ALTER TABLE produtos_aud ADD COLUMN peso_liquido_kg DECIMAL(12,4);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'produtos_aud' AND LOWER(column_name) = 'volume_m3') THEN
    ALTER TABLE produtos_aud ADD COLUMN volume_m3 DECIMAL(12,6);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'produtos_aud' AND LOWER(column_name) = 'altura_cm') THEN
    ALTER TABLE produtos_aud ADD COLUMN altura_cm DECIMAL(10,2);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'produtos_aud' AND LOWER(column_name) = 'largura_cm') THEN
    ALTER TABLE produtos_aud ADD COLUMN largura_cm DECIMAL(10,2);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'produtos_aud' AND LOWER(column_name) = 'comprimento_cm') THEN
    ALTER TABLE produtos_aud ADD COLUMN comprimento_cm DECIMAL(10,2);
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'produtos_aud' AND LOWER(column_name) = 'fragil') THEN
    ALTER TABLE produtos_aud ADD COLUMN fragil BOOLEAN;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'produtos_aud' AND LOWER(column_name) = 'exige_expedicao') THEN
    ALTER TABLE produtos_aud ADD COLUMN exige_expedicao BOOLEAN;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'produtos_aud' AND LOWER(column_name) = 'disponivel_area_venda') THEN
    ALTER TABLE produtos_aud ADD COLUMN disponivel_area_venda BOOLEAN;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'produtos_aud' AND LOWER(column_name) = 'controla_lote') THEN
    ALTER TABLE produtos_aud ADD COLUMN controla_lote BOOLEAN;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'produtos_aud' AND LOWER(column_name) = 'controla_serie') THEN
    ALTER TABLE produtos_aud ADD COLUMN controla_serie BOOLEAN;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'produtos_aud' AND LOWER(column_name) = 'exige_validade') THEN
    ALTER TABLE produtos_aud ADD COLUMN exige_validade BOOLEAN;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'produtos_aud' AND LOWER(column_name) = 'cuidados_especiais') THEN
    ALTER TABLE produtos_aud ADD COLUMN cuidados_especiais VARCHAR(255);
  END IF;

  -- 4. Evolucao de endereco
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'endereco' AND LOWER(column_name) = 'referencia') THEN
    ALTER TABLE endereco ADD COLUMN referencia VARCHAR(160) NULL;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'endereco' AND LOWER(column_name) = 'instrucoes_acesso') THEN
    ALTER TABLE endereco ADD COLUMN instrucoes_acesso VARCHAR(255) NULL;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'endereco' AND LOWER(column_name) = 'regiao_entrega_id') THEN
    ALTER TABLE endereco ADD COLUMN regiao_entrega_id BIGINT NULL;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'endereco' AND LOWER(column_name) = 'padrao_entrega') THEN
    ALTER TABLE endereco ADD COLUMN padrao_entrega BOOLEAN NOT NULL DEFAULT FALSE;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'endereco' AND LOWER(column_name) = 'latitude') THEN
    ALTER TABLE endereco ADD COLUMN latitude DECIMAL(10,7) NULL;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.COLUMNS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'endereco' AND LOWER(column_name) = 'longitude') THEN
    ALTER TABLE endereco ADD COLUMN longitude DECIMAL(10,7) NULL;
  END IF;
  IF NOT EXISTS (SELECT 1 FROM information_schema.STATISTICS WHERE table_schema = DATABASE() AND LOWER(table_name) = 'endereco' AND index_name = 'idx_endereco_regiao_entrega') THEN
    CREATE INDEX idx_endereco_regiao_entrega ON endereco (empresa_id, filial_id, regiao_entrega_id);
  END IF;
END$$
DELIMITER ;

CALL reconcile_v31_logistica_fundacao();
DROP PROCEDURE IF EXISTS reconcile_v31_logistica_fundacao;

-- 5. Parametros Logisticos por Filial
CREATE TABLE IF NOT EXISTS logistica_parametro_filial (
  id_logistica_parametro_filial BIGINT NOT NULL AUTO_INCREMENT,
  empresa_id BIGINT NOT NULL,
  filial_id BIGINT NOT NULL,
  politica_estoque VARCHAR(40) NOT NULL DEFAULT 'BAIXA_CAIXA_COM_CUSTODIA',
  reservar_pre_caixa BOOLEAN NOT NULL DEFAULT TRUE,
  exigir_conferencia_cega BOOLEAN NOT NULL DEFAULT FALSE,
  bloquear_sobrecarga_veiculo BOOLEAN NOT NULL DEFAULT TRUE,
  tolerancia_sobrecarga_pct DECIMAL(5,2) NOT NULL DEFAULT 0.00,
  permitir_agendamento_parcial BOOLEAN NOT NULL DEFAULT TRUE,
  prazo_minimo_horas_agendamento INT NOT NULL DEFAULT 2,
  prazo_validade_retirada_dias INT NOT NULL DEFAULT 7,
  sla_separacao_minutos INT NOT NULL DEFAULT 120,
  sla_expedicao_minutos INT NOT NULL DEFAULT 60,
  peso_limite_retirada_imediata_kg DECIMAL(12,4) NOT NULL DEFAULT 30.0000,
  volume_limite_retirada_imediata_m3 DECIMAL(12,6) NOT NULL DEFAULT 0.150000,
  criado_por VARCHAR(80),
  criado_em DATETIME NOT NULL,
  atualizado_em DATETIME,
  version BIGINT NOT NULL DEFAULT 0,
  PRIMARY KEY (id_logistica_parametro_filial),
  UNIQUE KEY uk_log_param_filial (empresa_id, filial_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 6. Enderecos Fisicos de Deposito / Armazem
CREATE TABLE IF NOT EXISTS logistica_deposito_endereco (
  id_logistica_deposito_endereco BIGINT NOT NULL AUTO_INCREMENT,
  empresa_id BIGINT NOT NULL,
  filial_id BIGINT NOT NULL,
  codigo VARCHAR(40) NOT NULL,
  deposito VARCHAR(60) NOT NULL DEFAULT 'PRINCIPAL',
  rua VARCHAR(30) NOT NULL,
  predio VARCHAR(30),
  nivel VARCHAR(30),
  apartamento VARCHAR(30),
  tipo_area VARCHAR(30) NOT NULL DEFAULT 'EXPEDICAO',
  capacidade_peso_kg DECIMAL(12,4),
  capacidade_volume_m3 DECIMAL(12,6),
  ordem_picking INT NOT NULL DEFAULT 100,
  ativo BOOLEAN NOT NULL DEFAULT TRUE,
  criado_por VARCHAR(80),
  criado_em DATETIME NOT NULL,
  atualizado_em DATETIME,
  version BIGINT NOT NULL DEFAULT 0,
  PRIMARY KEY (id_logistica_deposito_endereco),
  UNIQUE KEY uk_log_dep_end_cod (empresa_id, filial_id, codigo),
  INDEX idx_log_dep_end_tenant (empresa_id, filial_id, tipo_area, ativo)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 7. Regioes de Entrega
CREATE TABLE IF NOT EXISTS logistica_regiao_entrega (
  id_logistica_regiao_entrega BIGINT NOT NULL AUTO_INCREMENT,
  empresa_id BIGINT NOT NULL,
  filial_id BIGINT NOT NULL,
  codigo VARCHAR(40) NOT NULL,
  nome VARCHAR(120) NOT NULL,
  cidade VARCHAR(80),
  uf VARCHAR(2),
  cep_inicio VARCHAR(10),
  cep_fim VARCHAR(10),
  valor_frete_base DECIMAL(15,2) NOT NULL DEFAULT 0.00,
  prazo_padrao_dias INT NOT NULL DEFAULT 1,
  capacidade_padrao_pedidos INT NOT NULL DEFAULT 20,
  capacidade_padrao_peso_kg DECIMAL(12,4) NOT NULL DEFAULT 5000.0000,
  capacidade_padrao_volume_m3 DECIMAL(12,6) NOT NULL DEFAULT 30.000000,
  ativo BOOLEAN NOT NULL DEFAULT TRUE,
  criado_por VARCHAR(80),
  criado_em DATETIME NOT NULL,
  atualizado_em DATETIME,
  version BIGINT NOT NULL DEFAULT 0,
  PRIMARY KEY (id_logistica_regiao_entrega),
  UNIQUE KEY uk_log_regiao_cod (empresa_id, filial_id, codigo),
  INDEX idx_log_regiao_tenant (empresa_id, filial_id, ativo)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 8. Rotas e Bairros
CREATE TABLE IF NOT EXISTS logistica_rota (
  id_logistica_rota BIGINT NOT NULL AUTO_INCREMENT,
  empresa_id BIGINT NOT NULL,
  filial_id BIGINT NOT NULL,
  regiao_id BIGINT,
  codigo VARCHAR(40) NOT NULL,
  nome VARCHAR(120) NOT NULL,
  dias_semana VARCHAR(40) NOT NULL DEFAULT 'SEG,TER,QUA,QUI,SEX,SAB',
  turno_padrao VARCHAR(20) NOT NULL DEFAULT 'MANHA',
  distancia_estimada_km DECIMAL(10,2),
  tempo_estimado_min INT,
  ativo BOOLEAN NOT NULL DEFAULT TRUE,
  criado_por VARCHAR(80),
  criado_em DATETIME NOT NULL,
  atualizado_em DATETIME,
  version BIGINT NOT NULL DEFAULT 0,
  PRIMARY KEY (id_logistica_rota),
  UNIQUE KEY uk_log_rota_cod (empresa_id, filial_id, codigo),
  INDEX idx_log_rota_tenant (empresa_id, filial_id, ativo),
  CONSTRAINT fk_log_rota_regiao FOREIGN KEY (regiao_id) REFERENCES logistica_regiao_entrega(id_logistica_regiao_entrega) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS logistica_rota_bairro (
  id_logistica_rota_bairro BIGINT NOT NULL AUTO_INCREMENT,
  empresa_id BIGINT NOT NULL,
  filial_id BIGINT NOT NULL,
  rota_id BIGINT NOT NULL,
  bairro VARCHAR(100) NOT NULL,
  cidade VARCHAR(80) NOT NULL,
  uf VARCHAR(2) NOT NULL,
  cep_prefixo VARCHAR(10),
  ordem_atendimento INT NOT NULL DEFAULT 1,
  ativo BOOLEAN NOT NULL DEFAULT TRUE,
  criado_em DATETIME NOT NULL,
  atualizado_em DATETIME,
  version BIGINT NOT NULL DEFAULT 0,
  PRIMARY KEY (id_logistica_rota_bairro),
  INDEX idx_log_rota_bairro_rota (empresa_id, filial_id, rota_id),
  CONSTRAINT fk_log_rota_bairro_rota FOREIGN KEY (rota_id) REFERENCES logistica_rota(id_logistica_rota) ON DELETE CASCADE
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 9. Frota e Equipe (Veiculos, Motoristas, Ajudantes)
CREATE TABLE IF NOT EXISTS logistica_veiculo (
  id_logistica_veiculo BIGINT NOT NULL AUTO_INCREMENT,
  empresa_id BIGINT NOT NULL,
  filial_id BIGINT NOT NULL,
  placa VARCHAR(16) NOT NULL,
  modelo VARCHAR(80) NOT NULL,
  tipo_veiculo VARCHAR(30) NOT NULL DEFAULT 'CAMINHAO_TOCO',
  tara_kg DECIMAL(12,4) NOT NULL DEFAULT 0.0000,
  capacidade_peso_kg DECIMAL(12,4) NOT NULL DEFAULT 1000.0000,
  capacidade_volume_m3 DECIMAL(12,6) NOT NULL DEFAULT 10.000000,
  capacidade_paletes INT NOT NULL DEFAULT 0,
  status VARCHAR(30) NOT NULL DEFAULT 'DISPONIVEL',
  observacoes VARCHAR(255),
  ativo BOOLEAN NOT NULL DEFAULT TRUE,
  criado_por VARCHAR(80),
  criado_em DATETIME NOT NULL,
  atualizado_em DATETIME,
  version BIGINT NOT NULL DEFAULT 0,
  PRIMARY KEY (id_logistica_veiculo),
  UNIQUE KEY uk_log_veiculo_placa (empresa_id, filial_id, placa),
  INDEX idx_log_veiculo_tenant (empresa_id, filial_id, status, ativo)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS logistica_motorista (
  id_logistica_motorista BIGINT NOT NULL AUTO_INCREMENT,
  empresa_id BIGINT NOT NULL,
  filial_id BIGINT NOT NULL,
  usuario_id BIGINT,
  nome VARCHAR(120) NOT NULL,
  cpf VARCHAR(18) NOT NULL,
  cnh VARCHAR(24) NOT NULL,
  categoria_cnh VARCHAR(10) NOT NULL,
  validade_cnh DATE NOT NULL,
  telefone VARCHAR(20),
  status VARCHAR(30) NOT NULL DEFAULT 'DISPONIVEL',
  ativo BOOLEAN NOT NULL DEFAULT TRUE,
  criado_por VARCHAR(80),
  criado_em DATETIME NOT NULL,
  atualizado_em DATETIME,
  version BIGINT NOT NULL DEFAULT 0,
  PRIMARY KEY (id_logistica_motorista),
  UNIQUE KEY uk_log_motorista_cpf (empresa_id, filial_id, cpf),
  INDEX idx_log_motorista_tenant (empresa_id, filial_id, status, ativo)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS logistica_ajudante (
  id_logistica_ajudante BIGINT NOT NULL AUTO_INCREMENT,
  empresa_id BIGINT NOT NULL,
  filial_id BIGINT NOT NULL,
  usuario_id BIGINT,
  nome VARCHAR(120) NOT NULL,
  documento VARCHAR(20),
  telefone VARCHAR(20),
  status VARCHAR(30) NOT NULL DEFAULT 'DISPONIVEL',
  ativo BOOLEAN NOT NULL DEFAULT TRUE,
  criado_por VARCHAR(80),
  criado_em DATETIME NOT NULL,
  atualizado_em DATETIME,
  version BIGINT NOT NULL DEFAULT 0,
  PRIMARY KEY (id_logistica_ajudante),
  INDEX idx_log_ajudante_tenant (empresa_id, filial_id, status, ativo)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 10. Janelas, Capacidade Diaria e Bloqueios
CREATE TABLE IF NOT EXISTS logistica_janela_atendimento (
  id_logistica_janela_atendimento BIGINT NOT NULL AUTO_INCREMENT,
  empresa_id BIGINT NOT NULL,
  filial_id BIGINT NOT NULL,
  codigo VARCHAR(40) NOT NULL,
  nome VARCHAR(80) NOT NULL,
  hora_inicio TIME NOT NULL,
  hora_fim TIME NOT NULL,
  modalidade VARCHAR(30) NOT NULL DEFAULT 'ENTREGA_DOMICILIO',
  capacidade_pedidos INT NOT NULL DEFAULT 20,
  capacidade_peso_kg DECIMAL(12,4) NOT NULL DEFAULT 5000.0000,
  capacidade_volume_m3 DECIMAL(12,6) NOT NULL DEFAULT 30.000000,
  ativo BOOLEAN NOT NULL DEFAULT TRUE,
  criado_por VARCHAR(80),
  criado_em DATETIME NOT NULL,
  atualizado_em DATETIME,
  version BIGINT NOT NULL DEFAULT 0,
  PRIMARY KEY (id_logistica_janela_atendimento),
  UNIQUE KEY uk_log_janela_cod (empresa_id, filial_id, codigo),
  INDEX idx_log_janela_tenant (empresa_id, filial_id, modalidade, ativo)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS logistica_capacidade_dia (
  id_logistica_capacidade_dia BIGINT NOT NULL AUTO_INCREMENT,
  empresa_id BIGINT NOT NULL,
  filial_id BIGINT NOT NULL,
  data_entrega DATE NOT NULL,
  janela_id BIGINT NOT NULL,
  regiao_id BIGINT NOT NULL DEFAULT 0,
  capacidade_pedidos INT NOT NULL,
  pedidos_alocados INT NOT NULL DEFAULT 0,
  capacidade_peso_kg DECIMAL(12,4) NOT NULL,
  peso_alocado_kg DECIMAL(12,4) NOT NULL DEFAULT 0.0000,
  capacidade_volume_m3 DECIMAL(12,6) NOT NULL,
  volume_alocado_m3 DECIMAL(12,6) NOT NULL DEFAULT 0.000000,
  bloqueada BOOLEAN NOT NULL DEFAULT FALSE,
  criado_em DATETIME NOT NULL,
  atualizado_em DATETIME,
  version BIGINT NOT NULL DEFAULT 0,
  PRIMARY KEY (id_logistica_capacidade_dia),
  UNIQUE KEY uk_log_capacidade_slot (empresa_id, filial_id, data_entrega, janela_id, regiao_id),
  INDEX idx_log_cap_tenant_data (empresa_id, filial_id, data_entrega),
  CONSTRAINT fk_log_cap_janela FOREIGN KEY (janela_id) REFERENCES logistica_janela_atendimento(id_logistica_janela_atendimento) ON DELETE RESTRICT
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

CREATE TABLE IF NOT EXISTS logistica_bloqueio_calendario (
  id_logistica_bloqueio_calendario BIGINT NOT NULL AUTO_INCREMENT,
  empresa_id BIGINT NOT NULL,
  filial_id BIGINT NOT NULL,
  data_bloqueio DATE NOT NULL,
  janela_id BIGINT,
  regiao_id BIGINT,
  motivo VARCHAR(200) NOT NULL,
  tipo_bloqueio VARCHAR(30) NOT NULL DEFAULT 'FERIADO',
  ativo BOOLEAN NOT NULL DEFAULT TRUE,
  criado_por VARCHAR(80),
  criado_em DATETIME NOT NULL,
  atualizado_em DATETIME,
  version BIGINT NOT NULL DEFAULT 0,
  PRIMARY KEY (id_logistica_bloqueio_calendario),
  INDEX idx_log_bloq_tenant_data (empresa_id, filial_id, data_bloqueio, ativo)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;

-- 11. Motivos Padronizados de Ocorrencia
CREATE TABLE IF NOT EXISTS logistica_motivo_ocorrencia (
  id_logistica_motivo_ocorrencia BIGINT NOT NULL AUTO_INCREMENT,
  empresa_id BIGINT NOT NULL,
  filial_id BIGINT NOT NULL,
  codigo VARCHAR(40) NOT NULL,
  descricao VARCHAR(160) NOT NULL,
  categoria VARCHAR(30) NOT NULL DEFAULT 'ENTREGA',
  exige_foto BOOLEAN NOT NULL DEFAULT FALSE,
  permite_reagendamento BOOLEAN NOT NULL DEFAULT TRUE,
  gera_estorno_estoque BOOLEAN NOT NULL DEFAULT FALSE,
  ativo BOOLEAN NOT NULL DEFAULT TRUE,
  criado_por VARCHAR(80),
  criado_em DATETIME NOT NULL,
  atualizado_em DATETIME,
  version BIGINT NOT NULL DEFAULT 0,
  PRIMARY KEY (id_logistica_motivo_ocorrencia),
  UNIQUE KEY uk_log_motivo_ocorr_cod (empresa_id, filial_id, codigo),
  INDEX idx_log_motivo_ocorr_tenant (empresa_id, filial_id, categoria, ativo)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_unicode_ci;
