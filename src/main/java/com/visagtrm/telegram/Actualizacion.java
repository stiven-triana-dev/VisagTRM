package com.visagtrm.telegram;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

@JsonIgnoreProperties(ignoreUnknown = true)
public record Actualizacion(@JsonProperty("update_id") long id, @JsonProperty("message") Mensaje mensaje) {

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Mensaje(@JsonProperty("chat") Chat chat, @JsonProperty("from") Remitente remitente, @JsonProperty("text") String texto) {
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Chat(@JsonProperty("id") long id, @JsonProperty("type") String tipo) {

        public boolean esPrivado() {
            return "private".equals(tipo);
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Remitente(@JsonProperty("first_name") String nombre) {
    }
}
