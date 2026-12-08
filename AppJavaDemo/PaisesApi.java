import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.Normalizer;
import java.util.HashMap;
import java.util.Map;

/**
 * API REST de países. Sin dependencias externas.
 *
 * Compilar: javac PaisesApi.java
 * Ejecutar: java PaisesApi [puerto] [archivo]
 * Consultar: curl "http://localhost:8080/api/pais?nombre=Chile"
 *            curl "http://localhost:8080/api/pais/Chile"
 */
public class PaisesApi {

    record Pais(String nombre, String capital, String iso, String moneda) {}

    private static final Map<String, Pais> PAISES = new HashMap<>();

    public static void main(String[] args) throws IOException {
        int puerto = args.length > 0 ? Integer.parseInt(args[0]) : 8080;
        Path archivo = Path.of(args.length > 1 ? args[1] : "paises.txt");
        cargar(archivo);
        System.out.println("Países cargados: " + PAISES.size());

        HttpServer server = HttpServer.create(new InetSocketAddress(puerto), 0);
        server.createContext("/api/pais", PaisesApi::manejar);
        server.start();
        System.out.println("Servidor en http://localhost:" + puerto + "/api/pais?nombre=Chile");
    }

    static void cargar(Path archivo) throws IOException {
        for (String linea : Files.readAllLines(archivo, StandardCharsets.UTF_8)) {
            linea = linea.trim();
            if (linea.isEmpty() || linea.startsWith("#")) continue;
            String[] c = linea.split(";");
            if (c.length < 4) continue;
            Pais p = new Pais(c[0].trim(), c[1].trim(), c[2].trim(), c[3].trim());
            PAISES.put(normalizar(p.nombre()), p);
        }
    }

    static void manejar(HttpExchange ex) throws IOException {
        try {
            if (!ex.getRequestMethod().equals("GET")) {
                responder(ex, 405, "{\"error\":\"Método no permitido\"}");
                return;
            }
            String nombre = extraerNombre(ex);
            if (nombre == null || nombre.isBlank()) {
                responder(ex, 400, "{\"error\":\"Falta el parámetro 'nombre'\"}");
                return;
            }
            Pais p = PAISES.get(normalizar(nombre));
            if (p == null) {
                responder(ex, 404, "{\"error\":\"País no encontrado: " + esc(nombre) + "\"}");
                return;
            }
            responder(ex, 200, "{\"pais\":\"" + esc(p.nombre()) + "\",\"capital\":\"" + esc(p.capital())
                    + "\",\"iso\":\"" + esc(p.iso()) + "\",\"moneda\":\"" + esc(p.moneda()) + "\"}");
        } catch (Exception e) {
            responder(ex, 500, "{\"error\":\"Error interno\"}");
        }
    }

    // Soporta /api/pais?nombre=X y /api/pais/X
    static String extraerNombre(HttpExchange ex) {
        String query = ex.getRequestURI().getRawQuery();
        if (query != null) {
            for (String par : query.split("&")) {
                if (par.startsWith("nombre=")) {
                    return URLDecoder.decode(par.substring(7), StandardCharsets.UTF_8);
                }
            }
        }
        String ruta = ex.getRequestURI().getRawPath();
        String base = "/api/pais/";
        if (ruta.startsWith(base) && ruta.length() > base.length()) {
            return URLDecoder.decode(ruta.substring(base.length()), StandardCharsets.UTF_8);
        }
        return null;
    }

    // Ignora mayúsculas y acentos
    static String normalizar(String s) {
        return Normalizer.normalize(s.trim(), Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "").toLowerCase();
    }

    static String esc(String s) {
        return s.replace("\\", "\\\\").replace("\"", "\\\"");
    }

    static void responder(HttpExchange ex, int codigo, String json) throws IOException {
        byte[] datos = json.getBytes(StandardCharsets.UTF_8);
        ex.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        ex.sendResponseHeaders(codigo, datos.length);
        ex.getResponseBody().write(datos);
        ex.close();
    }
}
