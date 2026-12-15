-- ============================================================================
-- V35: Logistica - Transporte, Acompanhamento Cronologico, Comprovante de
--      Entrega (POD), Evidencias Binarias + LGPD, Questionario de Qualidade,
--      Ocorrencias, Retorno de Mercadorias e Outbox de Notificacoes
-- Dialeto: H2 (MODE=MySQL;DATABASE_TO_LOWER=TRUE)
-- ============================================================================

-- 1. Historico Cronologico de Eventos Logisticos
CREATE TABLE IF NOT EXISTS logistica_historico_evento (
  id_logistica_historico_evento BIGINT PRIMARY KEY AUTO_INCREMENT,
  empresa_id BIGINT NOT NULL,
  filial_id BIGINT NOT NULL,
  ordem_entrega_id BIGINT,
  carga_id BIGINT,
  agendamento_id BIGINT,
  venda_id BIGINT,
  etapa VARCHAR(40) NOT NULL,
  status_anterior VARCHAR(40),
  status_novo VARCHAR(40),
  descricao VARCHAR(500),
  ator_usuario_id BIGINT,
  ator_nome VARCHAR(120),
  origem VARCHAR(30) NOT NULL DEFAULT 'WEB',
  latitude DECIMAL(10,7),
  longitude DECIMAL(10,7),
  precisao_m DECIMAL(10,2),
  captured_at_client DATETIME,
  client_event_id VARCHAR(128),
  ocorrido_em DATETIME NOT NULL,
  criado_em DATETIME NOT NULL,
  atualizado_em DATETIME,
  version BIGINT NOT NULL DEFAULT 0
);
CREATE INDEX IF NOT EXISTS idx_log_hist_ev_ordem ON logistica_historico_evento (empresa_id, filial_id, ordem_entrega_id, ocorrido_em);
CREATE INDEX IF NOT EXISTS idx_log_hist_ev_carga ON logistica_historico_evento (empresa_id, filial_id, carga_id, ocorrido_em);
CREATE INDEX IF NOT EXISTS idx_log_hist_ev_venda ON logistica_historico_evento (empresa_id, filial_id, venda_id, ocorrido_em);
CREATE INDEX IF NOT EXISTS idx_log_hist_ev_client ON logistica_historico_evento (empresa_id, filial_id, client_event_id);

-- 2. Evidencias Binarias (Assinatura POD, Foto POD, Foto Ocorrencia, Documento Retorno)
CREATE TABLE IF NOT EXISTS logistica_evidencia_arquivo (
  id_logistica_evidencia_arquivo BIGINT PRIMARY KEY AUTO_INCREMENT,
  empresa_id BIGINT NOT NULL,
  filial_id BIGINT NOT NULL,
  tipo_evidencia VARCHAR(30) NOT NULL,
  referencia_tipo VARCHAR(40),
  referencia_id BIGINT,
  storage_key VARCHAR(255) NOT NULL,
  nome_original VARCHAR(180) NOT NULL,
  mime_type VARCHAR(60) NOT NULL,
  tamanho_bytes BIGINT NOT NULL,
  sha256 VARCHAR(64) NOT NULL,
  retencao_ate DATETIME,
  anonimizado_em DATETIME,
  expurgado_em DATETIME,
  criado_por_usuario_id BIGINT,
  criado_em DATETIME NOT NULL,
  atualizado_em DATETIME,
  version BIGINT NOT NULL DEFAULT 0,
  CONSTRAINT uk_log_evidencia_storage UNIQUE (empresa_id, storage_key)
);
CREATE INDEX IF NOT EXISTS idx_log_evidencia_ref ON logistica_evidencia_arquivo (empresa_id, filial_id, referencia_tipo, referencia_id);
CREATE INDEX IF NOT EXISTS idx_log_evidencia_retencao ON logistica_evidencia_arquivo (retencao_ate, expurgado_em);

-- 3. Comprovante de Entrega (POD)
CREATE TABLE IF NOT EXISTS logistica_comprovante_entrega (
  id_logistica_comprovante_entrega BIGINT PRIMARY KEY AUTO_INCREMENT,
  empresa_id BIGINT NOT NULL,
  filial_id BIGINT NOT NULL,
  ordem_entrega_id BIGINT NOT NULL,
  carga_id BIGINT,
  tipo_entrega VARCHAR(20) NOT NULL,
  recebedor_nome VARCHAR(160) NOT NULL,
  recebedor_documento VARCHAR(40),
  entregue_em DATETIME NOT NULL,
  observacoes VARCHAR(500),
  assinatura_evidencia_id BIGINT,
  foto_evidencia_id BIGINT,
  latitude DECIMAL(10,7),
  longitude DECIMAL(10,7),
  precisao_m DECIMAL(10,2),
  captured_at_client DATETIME,
  client_event_id VARCHAR(128),
  registrado_por_usuario_id BIGINT,
  idempotency_key VARCHAR(128),
  anonimizado_em DATETIME,
  criado_em DATETIME NOT NULL,
  atualizado_em DATETIME,
  version BIGINT NOT NULL DEFAULT 0,
  CONSTRAINT uk_log_pod_idemp UNIQUE (empresa_id, idempotency_key),
  CONSTRAINT fk_log_pod_ordem FOREIGN KEY (ordem_entrega_id) REFERENCES logistica_ordem_entrega(id_logistica_ordem_entrega) ON DELETE RESTRICT,
  CONSTRAINT fk_log_pod_assinatura FOREIGN KEY (assinatura_evidencia_id) REFERENCES logistica_evidencia_arquivo(id_logistica_evidencia_arquivo) ON DELETE SET NULL,
  CONSTRAINT fk_log_pod_foto FOREIGN KEY (foto_evidencia_id) REFERENCES logistica_evidencia_arquivo(id_logistica_evidencia_arquivo) ON DELETE SET NULL
);
CREATE INDEX IF NOT EXISTS idx_log_pod_ordem ON logistica_comprovante_entrega (empresa_id, filial_id, ordem_entrega_id);
CREATE INDEX IF NOT EXISTS idx_log_pod_carga ON logistica_comprovante_entrega (empresa_id, filial_id, carga_id);
CREATE INDEX IF NOT EXISTS idx_log_pod_client ON logistica_comprovante_entrega (empresa_id, client_event_id);
CREATE INDEX IF NOT EXISTS idx_log_pod_lgpd ON logistica_comprovante_entrega (entregue_em, anonimizado_em);

-- 4. Itens do Comprovante de Entrega (POD)
CREATE TABLE IF NOT EXISTS logistica_comprovante_item (
  id_logistica_comprovante_item BIGINT PRIMARY KEY AUTO_INCREMENT,
  empresa_id BIGINT NOT NULL,
  filial_id BIGINT NOT NULL,
  comprovante_id BIGINT NOT NULL,
  ordem_entrega_item_id BIGINT NOT NULL,
  produto_id BIGINT NOT NULL,
  quantidade_programada DECIMAL(15,4) NOT NULL,
  quantidade_entregue DECIMAL(15,4) NOT NULL DEFAULT 0.0000,
  quantidade_nao_entregue DECIMAL(15,4) NOT NULL DEFAULT 0.0000,
  motivo_nao_entrega VARCHAR(255),
  criado_em DATETIME NOT NULL,
  atualizado_em DATETIME,
  version BIGINT NOT NULL DEFAULT 0,
  CONSTRAINT fk_log_pod_item_pod FOREIGN KEY (comprovante_id) REFERENCES logistica_comprovante_entrega(id_logistica_comprovante_entrega) ON DELETE CASCADE
);
CREATE INDEX IF NOT EXISTS idx_log_pod_item_pod ON logistica_comprovante_item (comprovante_id);
CREATE INDEX IF NOT EXISTS idx_log_pod_item_oe_item ON logistica_comprovante_item (empresa_id, filial_id, ordem_entrega_item_id);

-- 5. Questionario de Qualidade Pos-Entrega
CREATE TABLE IF NOT EXISTS logistica_questionario_qualidade (
  id_logistica_questionario_qualidade BIGINT PRIMARY KEY AUTO_INCREMENT,
  empresa_id BIGINT NOT NULL,
  filial_id BIGINT NOT NULL,
  ordem_entrega_id BIGINT NOT NULL,
  comprovante_id BIGINT,
  nota_geral INT NOT NULL,
  pontualidade_ok BOOLEAN NOT NULL DEFAULT TRUE,
  integridade_ok BOOLEAN NOT NULL DEFAULT TRUE,
  atendimento_ok BOOLEAN NOT NULL DEFAULT TRUE,
  comentario VARCHAR(500),
  respondido_por VARCHAR(120),
  respondido_em DATETIME NOT NULL,
  criado_em DATETIME NOT NULL,
  atualizado_em DATETIME,
  version BIGINT NOT NULL DEFAULT 0,
  CONSTRAINT fk_log_qual_ordem FOREIGN KEY (ordem_entrega_id) REFERENCES logistica_ordem_entrega(id_logistica_ordem_entrega) ON DELETE CASCADE,
  CONSTRAINT fk_log_qual_pod FOREIGN KEY (comprovante_id) REFERENCES logistica_comprovante_entrega(id_logistica_comprovante_entrega) ON DELETE SET NULL
);
CREATE INDEX IF NOT EXISTS idx_log_qual_ordem ON logistica_questionario_qualidade (empresa_id, filial_id, ordem_entrega_id);
CREATE INDEX IF NOT EXISTS idx_log_qual_pod ON logistica_questionario_qualidade (empresa_id, filial_id, comprovante_id);

-- 6. Ocorrencias Logisticas (Schema preparado para Lote 5)
CREATE TABLE IF NOT EXISTS logistica_ocorrencia (
  id_logistica_ocorrencia BIGINT PRIMARY KEY AUTO_INCREMENT,
  empresa_id BIGINT NOT NULL,
  filial_id BIGINT NOT NULL,
  ordem_entrega_id BIGINT,
  carga_id BIGINT,
  venda_id BIGINT,
  motivo_id BIGINT,
  tipo_codigo VARCHAR(40) NOT NULL,
  descricao VARCHAR(500) NOT NULL,
  encaminhamento VARCHAR(30) NOT NULL,
  status VARCHAR(30) NOT NULL DEFAULT 'ABERTA',
  evidencia_id BIGINT,
  responsavel_usuario_id BIGINT,
  ocorrido_em DATETIME NOT NULL,
  resolvido_em DATETIME,
  resolucao_observacao VARCHAR(500),
  itens_json TEXT,
  idempotency_key VARCHAR(128),
  criado_em DATETIME NOT NULL,
  atualizado_em DATETIME,
  version BIGINT NOT NULL DEFAULT 0,
  CONSTRAINT uk_log_ocorr_idemp UNIQUE (empresa_id, idempotency_key)
);
CREATE INDEX IF NOT EXISTS idx_log_ocorr_tenant_status ON logistica_ocorrencia (empresa_id, filial_id, status, ocorrido_em);
CREATE INDEX IF NOT EXISTS idx_log_ocorr_ordem ON logistica_ocorrencia (empresa_id, filial_id, ordem_entrega_id);
CREATE INDEX IF NOT EXISTS idx_log_ocorr_carga ON logistica_ocorrencia (empresa_id, filial_id, carga_id);

-- 7. Retorno de Mercadorias (Schema preparado para Lote 5)
CREATE TABLE IF NOT EXISTS logistica_retorno_mercadoria (
  id_logistica_retorno_mercadoria BIGINT PRIMARY KEY AUTO_INCREMENT,
  empresa_id BIGINT NOT NULL,
  filial_id BIGINT NOT NULL,
  carga_id BIGINT NOT NULL,
  ordem_entrega_id BIGINT,
  ocorrencia_id BIGINT,
  status VARCHAR(30) NOT NULL DEFAULT 'AGUARDANDO_CONFERENCIA',
  conferente_usuario_id BIGINT,
  conferido_em DATETIME,
  observacoes VARCHAR(500),
  idempotency_key VARCHAR(128),
  criado_em DATETIME NOT NULL,
  atualizado_em DATETIME,
  version BIGINT NOT NULL DEFAULT 0,
  CONSTRAINT uk_log_retorno_idemp UNIQUE (empresa_id, idempotency_key)
);
CREATE INDEX IF NOT EXISTS idx_log_retorno_carga ON logistica_retorno_mercadoria (empresa_id, filial_id, carga_id, status);
CREATE INDEX IF NOT EXISTS idx_log_retorno_ordem ON logistica_retorno_mercadoria (empresa_id, filial_id, ordem_entrega_id);

-- 8. Itens do Retorno de Mercadorias (Schema preparado para Lote 5)
CREATE TABLE IF NOT EXISTS logistica_retorno_item (
  id_logistica_retorno_item BIGINT PRIMARY KEY AUTO_INCREMENT,
  empresa_id BIGINT NOT NULL,
  filial_id BIGINT NOT NULL,
  retorno_id BIGINT NOT NULL,
  ordem_entrega_item_id BIGINT,
  produto_id BIGINT NOT NULL,
  quantidade_retornada DECIMAL(15,4) NOT NULL,
  condicao_fisica VARCHAR(30) NOT NULL DEFAULT 'AGUARDANDO_AVALIACAO',
  acao_destino VARCHAR(30) NOT NULL DEFAULT 'AGUARDANDO_AVALIACAO',
  estoque_movimentacao_id BIGINT,
  devolucao_autorizada_por_usuario_id BIGINT,
  observacao VARCHAR(500),
  criado_em DATETIME NOT NULL,
  atualizado_em DATETIME,
  version BIGINT NOT NULL DEFAULT 0,
  CONSTRAINT fk_log_ret_item_ret FOREIGN KEY (retorno_id) REFERENCES logistica_retorno_mercadoria(id_logistica_retorno_mercadoria) ON DELETE CASCADE
);
CREATE INDEX IF NOT EXISTS idx_log_ret_item_ret ON logistica_retorno_item (retorno_id);
CREATE INDEX IF NOT EXISTS idx_log_ret_item_prod ON logistica_retorno_item (empresa_id, filial_id, produto_id);

-- 9. Outbox de Notificacoes Logisticas
CREATE TABLE IF NOT EXISTS logistica_notificacao_outbox (
  id_logistica_notificacao_outbox BIGINT PRIMARY KEY AUTO_INCREMENT,
  empresa_id BIGINT NOT NULL,
  filial_id BIGINT NOT NULL,
  evento_tipo VARCHAR(40) NOT NULL,
  canal VARCHAR(20) NOT NULL,
  referencia_tipo VARCHAR(40),
  referencia_id BIGINT,
  destinatario VARCHAR(180),
  assunto VARCHAR(200),
  payload_json TEXT,
  status VARCHAR(30) NOT NULL DEFAULT 'PENDENTE',
  tentativas INT NOT NULL DEFAULT 0,
  proxima_tentativa_em DATETIME,
  ultimo_erro VARCHAR(500),
  enviada_em DATETIME,
  idempotency_key VARCHAR(128),
  criado_em DATETIME NOT NULL,
  atualizado_em DATETIME,
  version BIGINT NOT NULL DEFAULT 0,
  CONSTRAINT uk_log_notif_outbox_idemp UNIQUE (empresa_id, idempotency_key)
);
CREATE INDEX IF NOT EXISTS idx_log_notif_outbox_tenant ON logistica_notificacao_outbox (empresa_id, filial_id, status, criado_em);
CREATE INDEX IF NOT EXISTS idx_log_notif_outbox_poll ON logistica_notificacao_outbox (status, proxima_tentativa_em);
