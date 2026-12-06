package cl.duocuc.apigateway;

import cl.duocuc.apigateway.config.FiltroJwt;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;
import org.springframework.cloud.gateway.filter.GatewayFilterChain;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.mock.http.server.reactive.MockServerHttpRequest;
import org.springframework.mock.web.server.MockServerWebExchange;
import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicBoolean;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class FiltroJwtTest {
    private static final String SECRETO = "clave-de-prueba-para-jwt-con-mas-de-32-bytes";
    private final FiltroJwt filtro = new FiltroJwt(SECRETO);

    @Test
    void rutasPublicasYPreflightPasanSinAutorizacion() {
        assertPasa(HttpMethod.GET, "/api/usuarios/login", null);
        assertPasa(HttpMethod.GET, "/api/usuarios/pregunta/1", null);
        assertPasa(HttpMethod.POST, "/api/usuarios/recuperar", null);
        assertPasa(HttpMethod.GET, "/api/roles/2", null);
        assertPasa(HttpMethod.POST, "/api/usuarios", null);
        assertPasa(HttpMethod.GET, "/api/usuarios/1/avatar", null);
        assertPasa(HttpMethod.GET, "/api/siniestros/1/archivo", null);
        assertPasa(HttpMethod.OPTIONS, "/api/siniestros", null);
    }

    @Test
    void rutaProtegidaSinBearerRecibe401() {
        assertRechaza(HttpMethod.GET, "/api/siniestros", null);
        assertRechaza(HttpMethod.GET, "/api/siniestros", "Basic abc");
        assertRechaza(HttpMethod.PUT, "/api/usuarios", null);
        assertRechaza(HttpMethod.POST, "/api/usuarios/1/avatar", null);
    }

    @Test
    void tokenInvalidoRecibe401() {
        assertRechaza(HttpMethod.GET, "/api/siniestros", "Bearer token-invalido");
    }

    @Test
    void tokenFirmadoPermiteRutaProtegida() {
        String token = Jwts.builder().subject("usuario-1")
                .signWith(Keys.hmacShaKeyFor(SECRETO.getBytes(StandardCharsets.UTF_8)))
                .compact();

        assertPasa(HttpMethod.GET, "/api/siniestros", "Bearer " + token);
        assertEquals(-1, filtro.getOrder());
    }

    private void assertPasa(HttpMethod metodo, String ruta, String autorizacion) {
        MockServerWebExchange intercambio = intercambio(metodo, ruta, autorizacion);
        AtomicBoolean paso = new AtomicBoolean();
        GatewayFilterChain cadena = exchange -> {
            paso.set(true);
            return Mono.empty();
        };

        filtro.filter(intercambio, cadena).block();

        assertTrue(paso.get(), ruta);
        assertEquals(null, intercambio.getResponse().getStatusCode());
    }

    private void assertRechaza(HttpMethod metodo, String ruta, String autorizacion) {
        MockServerWebExchange intercambio = intercambio(metodo, ruta, autorizacion);
        AtomicBoolean paso = new AtomicBoolean();
        GatewayFilterChain cadena = exchange -> {
            paso.set(true);
            return Mono.empty();
        };

        filtro.filter(intercambio, cadena).block();

        assertFalse(paso.get(), ruta);
        assertEquals(HttpStatus.UNAUTHORIZED, intercambio.getResponse().getStatusCode());
    }

    private MockServerWebExchange intercambio(HttpMethod metodo, String ruta, String autorizacion) {
        MockServerHttpRequest.BaseBuilder<?> peticion = MockServerHttpRequest.method(metodo, ruta);
        if (autorizacion != null) {
            peticion.header(HttpHeaders.AUTHORIZATION, autorizacion);
        }
        return MockServerWebExchange.from(peticion);
    }
}
