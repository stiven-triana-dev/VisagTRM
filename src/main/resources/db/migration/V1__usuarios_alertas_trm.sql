CREATE TABLE usuarios (
    chat_id BIGINT PRIMARY KEY,
    nombre VARCHAR(100),
    siguiente_numero INTEGER NOT NULL DEFAULT 1,
    creado_en TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE alertas (
    id BIGSERIAL PRIMARY KEY,
    chat_id BIGINT NOT NULL REFERENCES usuarios (chat_id) ON DELETE CASCADE,
    numero INTEGER NOT NULL,
    tipo VARCHAR(5) NOT NULL CHECK (tipo IN ('MENOR', 'MAYOR')),
    umbral NUMERIC(10, 2) NOT NULL CHECK (umbral BETWEEN 1000 AND 20000),
    ultimo_valor NUMERIC(10, 2),
    creada_en TIMESTAMPTZ NOT NULL DEFAULT now(),
    UNIQUE (chat_id, numero)
);

CREATE TABLE trm (
    desde DATE PRIMARY KEY,
    hasta DATE NOT NULL CHECK (hasta >= desde),
    valor NUMERIC(10, 2) NOT NULL CHECK (valor > 0),
    guardada_en TIMESTAMPTZ NOT NULL DEFAULT now()
);

CREATE TABLE mensajes_procesados (
    update_id BIGINT PRIMARY KEY,
    recibido_en TIMESTAMPTZ NOT NULL DEFAULT now()
);
