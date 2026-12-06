package cl.duocuc.usuarios;

import cl.duocuc.usuarios.client.RolClient;
import cl.duocuc.usuarios.config.DatosIniciales;
import cl.duocuc.usuarios.dto.*;
import cl.duocuc.usuarios.model.*;
import cl.duocuc.usuarios.repository.*;
import cl.duocuc.usuarios.service.*;
import io.jsonwebtoken.Jwts;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class UsuarioBehaviorTest {
    UsuarioRepository usuarios;
    AvatarRepository avatares;
    RolClient roles;
    UsuarioService servicio;

    @BeforeEach void iniciar() {
        usuarios = mock(UsuarioRepository.class);
        avatares = mock(AvatarRepository.class);
        roles = mock(RolClient.class);
        servicio = new UsuarioService(usuarios, roles, new ImagenService(), avatares, mock(TokenService.class));
        when(usuarios.save(any(Usuario.class))).thenAnswer(i -> i.getArgument(0));
        when(roles.obtener(anyString())).thenAnswer(i -> new RolDto(i.getArgument(0), "Asegurado"));
    }

    private Usuario usuario() {
        Usuario u = new Usuario();
        u.setId("u1"); u.setNombre("Ana"); u.setCorreo("ana@correo.cl");
        u.setContrasena("secreto"); u.setRolId("1"); u.setEstado("APROBADO");
        return u;
    }
    private void existente(Usuario u) { when(usuarios.findById("u1")).thenReturn(Optional.of(u)); }
    @AfterEach void limpiarContexto() { RequestContextHolder.resetRequestAttributes(); }
    private RegistroRequest registro(String nombre, String correo, String clave, String rol) {
        return new RegistroRequest(nombre, correo, clave, " 123 ", " Calle ", "Equipo", rol, " Mascota ", " GATO ");
    }
    private void estado(int codigo, Runnable operacion) {
        assertEquals(codigo, assertThrows(ResponseStatusException.class, operacion::run).getStatusCode().value());
    }

    @Test void registrarNormalizaDatosYDejaAseguradoPendiente() {
        UsuarioResponse r = servicio.registrar(registro("Ana", "ana@correo.cl", "secreto", null));
        assertEquals("PENDIENTE", r.estado()); assertEquals("1", r.rolId());
        var captor = org.mockito.ArgumentCaptor.forClass(Usuario.class);
        verify(usuarios).save(captor.capture());
        Usuario guardado = captor.getValue();
        assertEquals("123", guardado.getRut()); assertEquals("Calle", guardado.getDireccion());
        assertEquals("gato", guardado.getRespuesta()); assertEquals("Mascota", guardado.getPregunta());
    }
    @Test void registrarRolInternoSeAprueba() {
        assertEquals("APROBADO", servicio.registrar(registro("Ana", "ana@correo.cl", "secreto", "2")).estado());
    }
    @Test void registrarRechazaCamposYDuplicados() {
        estado(400, () -> servicio.registrar(registro(" ", "a@b.cl", "secreto", null)));
        estado(400, () -> servicio.registrar(registro("Ana", "a@b.cl", "corta", null)));
        when(usuarios.existsByCorreo("a@b.cl")).thenReturn(true);
        estado(409, () -> servicio.registrar(registro("Ana", "a@b.cl", "secreto", null)));
        verify(usuarios, never()).save(any());
    }
    @Test void registrarRechazaRolInexistente() {
        when(roles.obtener("9")).thenReturn(null);
        estado(400, () -> servicio.registrar(registro("Ana", "a@b.cl", "secreto", "9")));
    }
    @Test void preguntaYRecuperacionNormalizanRespuesta() {
        Usuario u = usuario(); u.setPregunta("Mascota"); u.setRespuesta("gato");
        when(usuarios.findByCorreo("ana@correo.cl")).thenReturn(Optional.of(u));
        assertEquals("Mascota", servicio.preguntaDe(" ana@correo.cl ").pregunta());
        servicio.recuperar(new RecuperarRequest(" ana@correo.cl ", " GATO ", "nueva123"));
        assertEquals("nueva123", u.getContrasena()); verify(usuarios).save(u);
    }
    @Test void preguntaYRecuperacionRechazanCuentasInvalidas() {
        estado(404, () -> servicio.preguntaDe("nadie"));
        estado(400, () -> servicio.recuperar(new RecuperarRequest("nadie", "x", "corta")));
        estado(404, () -> servicio.recuperar(new RecuperarRequest("nadie", "x", "nueva123")));
        Usuario u = usuario(); when(usuarios.findByCorreo("ana@correo.cl")).thenReturn(Optional.of(u));
        estado(404, () -> servicio.preguntaDe("ana@correo.cl"));
        u.setRespuesta("gato");
        estado(401, () -> servicio.recuperar(new RecuperarRequest("ana@correo.cl", "perro", "nueva123")));
    }
    @Test void listarFiltraYResuelveRolDesconocido() {
        when(usuarios.findByNombreContainingIgnoreCaseOrCorreoContainingIgnoreCaseOrderByNombreAsc("ana", "ana"))
                .thenReturn(List.of(usuario()));
        when(roles.listar()).thenReturn(List.of());
        List<UsuarioResponse> resultado = servicio.listar("ana");
        assertEquals(1, resultado.size()); assertEquals("", resultado.get(0).rolNombre());
    }
    @Test void obtenerYActualizarConservanDatosNoEditables() {
        Usuario u = usuario(); u.setDireccion("Original"); existente(u);
        assertEquals("Ana", servicio.obtener("u1").nombre());
        UsuarioResponse r = servicio.actualizar("u1", new ActualizarUsuarioRequest("Bea", "bea@correo.cl", " 456 ", "Otra", "B", "2"));
        assertEquals("Bea", r.nombre()); assertEquals("2", r.rolId());
        assertEquals("Original", u.getDireccion()); assertEquals("456", u.getRut());
        verify(usuarios).save(u);
    }
    @Test void actualizarRechazaCamposInvalidos() {
        existente(usuario());
        estado(400, () -> servicio.actualizar("u1", new ActualizarUsuarioRequest("", "a@b.cl", null, null, null, null)));
        when(usuarios.existsByCorreoAndIdNot("a@b.cl", "u1")).thenReturn(true);
        estado(409, () -> servicio.actualizar("u1", new ActualizarUsuarioRequest("Ana", "a@b.cl", null, null, null, null)));
        when(usuarios.existsByCorreoAndIdNot("a@b.cl", "u1")).thenReturn(false);
        when(roles.obtener("9")).thenReturn(null);
        estado(400, () -> servicio.actualizar("u1", new ActualizarUsuarioRequest("Ana", "a@b.cl", null, null, null, "9")));
    }
    @Test void cambiarContrasenaValidaActualYLargo() {
        Usuario u = usuario(); existente(u);
        estado(401, () -> servicio.cambiarContrasena("u1", new CambiarContrasenaRequest("mala", "nueva123")));
        estado(400, () -> servicio.cambiarContrasena("u1", new CambiarContrasenaRequest("secreto", "corta")));
        servicio.cambiarContrasena("u1", new CambiarContrasenaRequest("secreto", "nueva123"));
        assertEquals("nueva123", u.getContrasena()); verify(usuarios).save(u);
    }
    @Test void pendientesAprobarYRechazarCambianEstado() {
        Usuario u = usuario(); u.setEstado("PENDIENTE"); existente(u);
        when(usuarios.findByRolIdAndEstadoOrderByNombreAsc("1", "PENDIENTE")).thenReturn(List.of(u));
        assertEquals("PENDIENTE", servicio.pendientes().get(0).estado());
        assertEquals("RECHAZADO", servicio.rechazar("u1").estado());
        assertEquals("APROBADO", servicio.aprobar("u1").estado());
    }
    @Test void avatarGuardaBytesYPermiteLeerYEliminar() {
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(new MockHttpServletRequest()));
        Usuario u = usuario(); existente(u);
        byte[] bytes = {1, 2, 3};
        MockMultipartFile archivo = new MockMultipartFile("archivo", "foto.jpg", "image/jpeg", bytes);
        UsuarioResponse r = servicio.subirAvatar("u1", archivo);
        assertNotNull(r.avatarUrl()); assertTrue(r.avatarUrl().contains("/api/usuarios/u1/avatar"));
        var captor = org.mockito.ArgumentCaptor.forClass(Avatar.class);
        verify(avatares).save(captor.capture()); assertArrayEquals(bytes, captor.getValue().getContenido());
        assertEquals("u1", captor.getValue().getId());
        when(avatares.findById("u1")).thenReturn(Optional.of(captor.getValue()));
        assertArrayEquals(bytes, servicio.obtenerAvatar("u1"));
        servicio.eliminar("u1"); verify(usuarios).delete(u); verify(avatares).deleteById("u1");
    }
    @Test void avatarYBusquedaInformanAusencia() {
        estado(404, () -> servicio.obtener("u1"));
        existente(usuario());
        estado(404, () -> servicio.obtenerAvatar("u1"));
    }
    @Test void imagenValidaTipoTamanoYLectura() throws IOException {
        ImagenService imagen = new ImagenService();
        estado(400, () -> imagen.leer(new MockMultipartFile("a", new byte[0])));
        estado(400, () -> imagen.leer(new MockMultipartFile("a", "x.txt", "text/plain", new byte[]{1})));
        estado(400, () -> imagen.leer(new MockMultipartFile("a", "x.png", "image/png", new byte[2 * 1024 * 1024 + 1])));
        assertArrayEquals(new byte[]{1, 2}, imagen.leer(new MockMultipartFile("a", "x.png", "image/png", new byte[]{1, 2})));
        org.springframework.web.multipart.MultipartFile roto = mock(org.springframework.web.multipart.MultipartFile.class);
        when(roto.getContentType()).thenReturn("image/png"); when(roto.getSize()).thenReturn(1L);
        when(roto.getBytes()).thenThrow(new IOException("fallo"));
        estado(500, () -> imagen.leer(roto));
    }
    @Test void tokenIncluyeIdentidadRolYExpiracion() {
        String secreto = "01234567890123456789012345678901";
        String token = new TokenService(secreto, 2).generar(usuario());
        var claims = Jwts.parser().verifyWith(io.jsonwebtoken.security.Keys.hmacShaKeyFor(secreto.getBytes(StandardCharsets.UTF_8)))
                .build().parseSignedClaims(token).getPayload();
        assertEquals("u1", claims.getSubject()); assertEquals("ana@correo.cl", claims.get("correo"));
        assertEquals("1", claims.get("rol"));
        assertEquals(7200, (claims.getExpiration().getTime() - claims.getIssuedAt().getTime()) / 1000);
    }
    @Test void datosInicialesSoloSiRepositorioVacio() {
        DatosIniciales datos = new DatosIniciales(usuarios);
        when(usuarios.count()).thenReturn(1L);
        datos.run(); verify(usuarios, never()).saveAll(any());
        when(usuarios.count()).thenReturn(0L);
        datos.run();
        var captor = org.mockito.ArgumentCaptor.forClass(List.class);
        verify(usuarios).saveAll(captor.capture());
        List<?> muestra = captor.getValue(); assertEquals(13, muestra.size());
        assertEquals(8, muestra.stream().map(Usuario.class::cast).filter(u -> "1".equals(u.getRolId())).count());
        assertTrue(muestra.stream().map(Usuario.class::cast).allMatch(u -> "APROBADO".equals(u.getEstado())));
    }
}
