CREATE TABLE avisos (
    id BIGSERIAL PRIMARY KEY,
    alerta_id BIGINT NOT NULL REFERENCES alertas (id) ON DELETE CASCADE,
    trm_desde DATE NOT NULL REFERENCES trm (desde),
    chat_id BIGINT NOT NULL,
    texto VARCHAR(500) NOT NULL,
    estado VARCHAR(10) NOT NULL DEFAULT 'PENDIENTE' CHECK (estado IN ('PENDIENTE', 'ENVIADO')),
    creado_en TIMESTAMPTZ NOT NULL DEFAULT now(),
    enviado_en TIMESTAMPTZ,
    UNIQUE (alerta_id, trm_desde)
);

CREATE INDEX avisos_pendientes ON avisos (creado_en) WHERE estado = 'PENDIENTE';
