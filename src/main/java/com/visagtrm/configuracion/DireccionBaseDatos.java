package com.visagtrm.configuracion;

import java.net.URI;
import java.net.URISyntaxException;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.stream.Collectors;

public final class DireccionBaseDatos {

    public record Conexion(String url, String usuario, String clave) {
    }

    private DireccionBaseDatos() {
    }

    public static Conexion convertir(String direccion) {
        URI uri;
        try {
            uri = new URI(direccion.trim());
        } catch (URISyntaxException e) {
            throw new IllegalArgumentException("DATABASE_URL no es una dirección válida", e);
        }
        if (!"postgres".equals(uri.getScheme()) && !"postgresql".equals(uri.getScheme())) {
            throw new IllegalArgumentException("DATABASE_URL debe empezar por postgresql://");
        }
        if (uri.getHost() == null || uri.getRawUserInfo() == null || !uri.getRawUserInfo().contains(":")) {
            throw new IllegalArgumentException("DATABASE_URL debe traer servidor, usuario y clave");
        }
        String[] credenciales = uri.getRawUserInfo().split(":", 2);
        String puerto = uri.getPort() > 0 ? ":" + uri.getPort() : "";
        String base = uri.getRawPath() == null || uri.getRawPath().isBlank() ? "/postgres" : uri.getRawPath();
        String opciones = uri.getRawQuery() == null ? "" : Arrays.stream(uri.getRawQuery().split("&"))
                .filter(parametro -> parametro.startsWith("options="))
                .map(parametro -> "&" + parametro)
                .collect(Collectors.joining());
        String url = "jdbc:postgresql://" + uri.getHost() + puerto + base
                + "?sslmode=verify-full&sslfactory=org.postgresql.ssl.DefaultJavaSSLFactory" + opciones;
        return new Conexion(url, decodificar(credenciales[0]), decodificar(credenciales[1]));
    }

    private static String decodificar(String texto) {
        return URLDecoder.decode(texto, StandardCharsets.UTF_8);
    }
}
