-- ============================================================================
-- V31: Fundacao Logistica (ADR-010) - Evolucao Venda/Produto/Endereco +
--      Parametros, Cadastros Base e Controle de Capacidade por Janela/Regiao
-- Dialeto: H2 (MODE=MySQL;DATABASE_TO_LOWER=TRUE)
-- ============================================================================

-- 1. Evolucao de venda e venda_aud
ALTER TABLE venda ADD COLUMN IF NOT EXISTS valor_frete DECIMAL(15,2) NOT NULL DEFAULT 0.00;
ALTER TABLE venda ADD COLUMN IF NOT EXISTS tipo_entrega VARCHAR(30) NULL;
ALTER TABLE venda ADD COLUMN IF NOT EXISTS endereco_entrega_id BIGINT NULL;
CREATE INDEX IF NOT EXISTS idx_venda_endereco_entrega ON venda (endereco_entrega_id);

ALTER TABLE venda_aud ADD COLUMN IF NOT EXISTS valor_frete DECIMAL(15,2);
ALTER TABLE venda_aud ADD COLUMN IF NOT EXISTS tipo_entrega VARCHAR(30);
ALTER TABLE venda_aud ADD COLUMN IF NOT EXISTS endereco_entrega_id BIGINT;

-- 2. Evolucao de produto_venda e produto_venda_aud
ALTER TABLE produto_venda ADD COLUMN IF NOT EXISTS modalidade_entrega VARCHAR(30) NULL;
ALTER TABLE produto_venda ADD COLUMN IF NOT EXISTS qtd_retirada_imediata DECIMAL(15,4) NOT NULL DEFAULT 0.0000;
ALTER TABLE produto_venda ADD COLUMN IF NOT EXISTS qtd_retirada_expedicao DECIMAL(15,4) NOT NULL DEFAULT 0.0000;
ALTER TABLE produto_venda ADD COLUMN IF NOT EXISTS qtd_entrega_domicilio DECIMAL(15,4) NOT NULL DEFAULT 0.0000;

ALTER TABLE produto_venda_aud ADD COLUMN IF NOT EXISTS modalidade_entrega VARCHAR(30);
ALTER TABLE produto_venda_aud ADD COLUMN IF NOT EXISTS qtd_retirada_imediata DECIMAL(15,4);
ALTER TABLE produto_venda_aud ADD COLUMN IF NOT EXISTS qtd_retirada_expedicao DECIMAL(15,4);
ALTER TABLE produto_venda_aud ADD COLUMN IF NOT EXISTS qtd_entrega_domicilio DECIMAL(15,4);

-- 3. Evolucao de produtos e produtos_aud
ALTER TABLE produtos ADD COLUMN IF NOT EXISTS peso_bruto_kg DECIMAL(12,4) NOT NULL DEFAULT 0.0000;
ALTER TABLE produtos ADD COLUMN IF NOT EXISTS peso_liquido_kg DECIMAL(12,4) NOT NULL DEFAULT 0.0000;
ALTER TABLE produtos ADD COLUMN IF NOT EXISTS volume_m3 DECIMAL(12,6) NOT NULL DEFAULT 0.000000;
ALTER TABLE produtos ADD COLUMN IF NOT EXISTS altura_cm DECIMAL(10,2) NOT NULL DEFAULT 0.00;
ALTER TABLE produtos ADD COLUMN IF NOT EXISTS largura_cm DECIMAL(10,2) NOT NULL DEFAULT 0.00;
ALTER TABLE produtos ADD COLUMN IF NOT EXISTS comprimento_cm DECIMAL(10,2) NOT NULL DEFAULT 0.00;
ALTER TABLE produtos ADD COLUMN IF NOT EXISTS fragil BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE produtos ADD COLUMN IF NOT EXISTS exige_expedicao BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE produtos ADD COLUMN IF NOT EXISTS disponivel_area_venda BOOLEAN NOT NULL DEFAULT TRUE;
ALTER TABLE produtos ADD COLUMN IF NOT EXISTS controla_lote BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE produtos ADD COLUMN IF NOT EXISTS controla_serie BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE produtos ADD COLUMN IF NOT EXISTS exige_validade BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE produtos ADD COLUMN IF NOT EXISTS cuidados_especiais VARCHAR(255) NULL;

ALTER TABLE produtos_aud ADD COLUMN IF NOT EXISTS peso_bruto_kg DECIMAL(12,4);
ALTER TABLE produtos_aud ADD COLUMN IF NOT EXISTS peso_liquido_kg DECIMAL(12,4);
ALTER TABLE produtos_aud ADD COLUMN IF NOT EXISTS volume_m3 DECIMAL(12,6);
ALTER TABLE produtos_aud ADD COLUMN IF NOT EXISTS altura_cm DECIMAL(10,2);
ALTER TABLE produtos_aud ADD COLUMN IF NOT EXISTS largura_cm DECIMAL(10,2);
ALTER TABLE produtos_aud ADD COLUMN IF NOT EXISTS comprimento_cm DECIMAL(10,2);
ALTER TABLE produtos_aud ADD COLUMN IF NOT EXISTS fragil BOOLEAN;
ALTER TABLE produtos_aud ADD COLUMN IF NOT EXISTS exige_expedicao BOOLEAN;
ALTER TABLE produtos_aud ADD COLUMN IF NOT EXISTS disponivel_area_venda BOOLEAN;
ALTER TABLE produtos_aud ADD COLUMN IF NOT EXISTS controla_lote BOOLEAN;
ALTER TABLE produtos_aud ADD COLUMN IF NOT EXISTS controla_serie BOOLEAN;
ALTER TABLE produtos_aud ADD COLUMN IF NOT EXISTS exige_validade BOOLEAN;
ALTER TABLE produtos_aud ADD COLUMN IF NOT EXISTS cuidados_especiais VARCHAR(255);

-- 4. Evolucao de endereco
ALTER TABLE endereco ADD COLUMN IF NOT EXISTS referencia VARCHAR(160) NULL;
ALTER TABLE endereco ADD COLUMN IF NOT EXISTS instrucoes_acesso VARCHAR(255) NULL;
ALTER TABLE endereco ADD COLUMN IF NOT EXISTS regiao_entrega_id BIGINT NULL;
ALTER TABLE endereco ADD COLUMN IF NOT EXISTS padrao_entrega BOOLEAN NOT NULL DEFAULT FALSE;
ALTER TABLE endereco ADD COLUMN IF NOT EXISTS latitude DECIMAL(10,7) NULL;
ALTER TABLE endereco ADD COLUMN IF NOT EXISTS longitude DECIMAL(10,7) NULL;
CREATE INDEX IF NOT EXISTS idx_endereco_regiao_entrega ON endereco (empresa_id, filial_id, regiao_entrega_id);

-- 5. Parametros Logisticos por Filial
CREATE TABLE IF NOT EXISTS logistica_parametro_filial (
  id_logistica_parametro_filial BIGINT PRIMARY KEY AUTO_INCREMENT,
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
  CONSTRAINT uk_log_param_filial UNIQUE (empresa_id, filial_id)
);

-- 6. Enderecos Fisicos de Deposito / Armazem
CREATE TABLE IF NOT EXISTS logistica_deposito_endereco (
  id_logistica_deposito_endereco BIGINT PRIMARY KEY AUTO_INCREMENT,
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
  CONSTRAINT uk_log_dep_end_cod UNIQUE (empresa_id, filial_id, codigo)
);
CREATE INDEX IF NOT EXISTS idx_log_dep_end_tenant ON logistica_deposito_endereco (empresa_id, filial_id, tipo_area, ativo);

-- 7. Regioes de Entrega
CREATE TABLE IF NOT EXISTS logistica_regiao_entrega (
  id_logistica_regiao_entrega BIGINT PRIMARY KEY AUTO_INCREMENT,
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
  CONSTRAINT uk_log_regiao_cod UNIQUE (empresa_id, filial_id, codigo)
);
CREATE INDEX IF NOT EXISTS idx_log_regiao_tenant ON logistica_regiao_entrega (empresa_id, filial_id, ativo);

-- 8. Rotas e Bairros
CREATE TABLE IF NOT EXISTS logistica_rota (
  id_logistica_rota BIGINT PRIMARY KEY AUTO_INCREMENT,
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
  CONSTRAINT uk_log_rota_cod UNIQUE (empresa_id, filial_id, codigo),
  CONSTRAINT fk_log_rota_regiao FOREIGN KEY (regiao_id) REFERENCES logistica_regiao_entrega(id_logistica_regiao_entrega) ON DELETE RESTRICT
);
CREATE INDEX IF NOT EXISTS idx_log_rota_tenant ON logistica_rota (empresa_id, filial_id, ativo);

CREATE TABLE IF NOT EXISTS logistica_rota_bairro (
  id_logistica_rota_bairro BIGINT PRIMARY KEY AUTO_INCREMENT,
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
  CONSTRAINT fk_log_rota_bairro_rota FOREIGN KEY (rota_id) REFERENCES logistica_rota(id_logistica_rota) ON DELETE CASCADE
);
CREATE INDEX IF NOT EXISTS idx_log_rota_bairro_rota ON logistica_rota_bairro (empresa_id, filial_id, rota_id);

-- 9. Frota e Equipe (Veiculos, Motoristas, Ajudantes)
CREATE TABLE IF NOT EXISTS logistica_veiculo (
  id_logistica_veiculo BIGINT PRIMARY KEY AUTO_INCREMENT,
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
  CONSTRAINT uk_log_veiculo_placa UNIQUE (empresa_id, filial_id, placa)
);
CREATE INDEX IF NOT EXISTS idx_log_veiculo_tenant ON logistica_veiculo (empresa_id, filial_id, status, ativo);

CREATE TABLE IF NOT EXISTS logistica_motorista (
  id_logistica_motorista BIGINT PRIMARY KEY AUTO_INCREMENT,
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
  CONSTRAINT uk_log_motorista_cpf UNIQUE (empresa_id, filial_id, cpf)
);
CREATE INDEX IF NOT EXISTS idx_log_motorista_tenant ON logistica_motorista (empresa_id, filial_id, status, ativo);

CREATE TABLE IF NOT EXISTS logistica_ajudante (
  id_logistica_ajudante BIGINT PRIMARY KEY AUTO_INCREMENT,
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
  version BIGINT NOT NULL DEFAULT 0
);
CREATE INDEX IF NOT EXISTS idx_log_ajudante_tenant ON logistica_ajudante (empresa_id, filial_id, status, ativo);

-- 10. Janelas, Capacidade Diaria e Bloqueios
CREATE TABLE IF NOT EXISTS logistica_janela_atendimento (
  id_logistica_janela_atendimento BIGINT PRIMARY KEY AUTO_INCREMENT,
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
  CONSTRAINT uk_log_janela_cod UNIQUE (empresa_id, filial_id, codigo)
);
CREATE INDEX IF NOT EXISTS idx_log_janela_tenant ON logistica_janela_atendimento (empresa_id, filial_id, modalidade, ativo);

CREATE TABLE IF NOT EXISTS logistica_capacidade_dia (
  id_logistica_capacidade_dia BIGINT PRIMARY KEY AUTO_INCREMENT,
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
  CONSTRAINT fk_log_cap_janela FOREIGN KEY (janela_id) REFERENCES logistica_janela_atendimento(id_logistica_janela_atendimento) ON DELETE RESTRICT,
  CONSTRAINT uk_log_capacidade_slot UNIQUE (empresa_id, filial_id, data_entrega, janela_id, regiao_id)
);
CREATE INDEX IF NOT EXISTS idx_log_cap_tenant_data ON logistica_capacidade_dia (empresa_id, filial_id, data_entrega);

CREATE TABLE IF NOT EXISTS logistica_bloqueio_calendario (
  id_logistica_bloqueio_calendario BIGINT PRIMARY KEY AUTO_INCREMENT,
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
  version BIGINT NOT NULL DEFAULT 0
);
CREATE INDEX IF NOT EXISTS idx_log_bloq_tenant_data ON logistica_bloqueio_calendario (empresa_id, filial_id, data_bloqueio, ativo);

-- 11. Motivos Padronizados de Ocorrencia
CREATE TABLE IF NOT EXISTS logistica_motivo_ocorrencia (
  id_logistica_motivo_ocorrencia BIGINT PRIMARY KEY AUTO_INCREMENT,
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
  CONSTRAINT uk_log_motivo_ocorr_cod UNIQUE (empresa_id, filial_id, codigo)
);
CREATE INDEX IF NOT EXISTS idx_log_motivo_ocorr_tenant ON logistica_motivo_ocorrencia (empresa_id, filial_id, categoria, ativo);
