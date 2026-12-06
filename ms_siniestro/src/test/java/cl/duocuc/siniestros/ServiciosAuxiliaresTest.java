package cl.duocuc.siniestros;

import cl.duocuc.siniestros.dto.*;
import cl.duocuc.siniestros.model.*;
import cl.duocuc.siniestros.repository.*;
import cl.duocuc.siniestros.service.*;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ServiciosAuxiliaresTest {
    private Siniestro caso() {
        Siniestro s = new Siniestro();
        s.setId("s1"); s.setNumero("SIN-1"); s.setAseguradoId("a1"); s.setLiquidadorId("l1");
        s.setEtapa("CERRADO");
        return s;
    }

    private void estado(int esperado, Runnable accion) {
        assertEquals(esperado, assertThrows(ResponseStatusException.class, accion::run).getStatusCode().value());
    }

    @Test void avisosSeGuardanSoloConDestinatarioYSePuedenLeer() {
        AvisoRepository repo = mock(AvisoRepository.class);
        AvisoService svc = new AvisoService(repo);
        svc.crear(caso(), null, "omitido");
        verify(repo, never()).save(any());
        svc.crear(caso(), "a1", "Nuevo estado");
        var captor = org.mockito.ArgumentCaptor.forClass(Aviso.class);
        verify(repo).save(captor.capture());
        assertEquals("s1", captor.getValue().getSiniestroId());
        assertEquals("Nuevo estado", captor.getValue().getMensaje());
        assertFalse(captor.getValue().isLeido());
        when(repo.findByDestinatarioIdOrderByIdDesc("a1")).thenReturn(List.of(captor.getValue()));
        when(repo.countByDestinatarioIdAndLeidoFalse("a1")).thenReturn(1L);
        assertEquals(1, svc.listar("a1").size());
        assertEquals(1, svc.sinLeer("a1"));
        when(repo.findById("n1")).thenReturn(Optional.of(captor.getValue()));
        when(repo.save(any())).thenAnswer(i -> i.getArgument(0));
        assertTrue(svc.marcarLeido("n1").isLeido());
        estado(404, () -> svc.marcarLeido("ausente"));
    }

    @Test void archivoValidaTipoContenidoYExtension() throws Exception {
        ArchivoService svc = new ArchivoService();
        var pdf = new MockMultipartFile("archivo", "factura.pdf", "application/pdf", new byte[]{1,2});
        assertArrayEquals(new byte[]{1,2}, svc.leer(pdf));
        assertEquals(".pdf", svc.extensionDe("application/pdf"));
        assertEquals(".jpg", svc.extensionDe("image/png"));
        estado(400, () -> svc.leer(new MockMultipartFile("archivo", new byte[0])));
        estado(400, () -> svc.leer(new MockMultipartFile("archivo", "x.txt", "text/plain", new byte[]{1})));
        var roto = mock(org.springframework.web.multipart.MultipartFile.class);
        when(roto.isEmpty()).thenReturn(false);
        when(roto.getContentType()).thenReturn("image/jpeg");
        when(roto.getBytes()).thenThrow(new java.io.IOException("fallo"));
        estado(500, () -> svc.leer(roto));
    }

    @Test void solicitudesValidanYTransicionanEstados() {
        SolicitudRepository repo = mock(SolicitudRepository.class);
        SiniestroRepository casos = mock(SiniestroRepository.class);
        AvisoService avisos = mock(AvisoService.class);
        SolicitudService svc = new SolicitudService(repo, casos, avisos);
        when(casos.findById("s1")).thenReturn(Optional.of(caso()));
        when(repo.save(any())).thenAnswer(i -> i.getArgument(0));
        when(repo.findBySiniestroIdOrderByIdDesc("s1")).thenReturn(List.of());
        assertTrue(svc.listar("s1").isEmpty());
        estado(400, () -> svc.crear("s1", new SolicitudRequest(" ", "", "")));
        estado(404, () -> svc.crear("otro", new SolicitudRequest("Cédula", null, null)));
        Solicitud creada = svc.crear("s1", new SolicitudRequest(" Cédula ", " Entregar legible ", " Liquidador "));
        assertEquals("Cédula", creada.getTipoDocumento());
        assertEquals("Entregar legible", creada.getComentario());
        assertEquals("PENDIENTE", creada.getEstado());
        verify(avisos).crear(any(), eq("a1"), contains("Cédula"));
        when(repo.findById("x")).thenReturn(Optional.of(creada));
        assertEquals("RECIBIDA", svc.marcarRecibida("x").getEstado());
        verify(avisos).crear(any(), eq("l1"), contains("Cédula"));
        estado(400, () -> svc.marcarRecibida("x"));
        estado(400, () -> svc.anular("x"));
        creada.setEstado("PENDIENTE");
        assertEquals("ANULADA", svc.anular("x").getEstado());
        estado(404, () -> svc.anular("inexistente"));
    }

    @Test void consultasYEvaluacionRespetanReglas() {
        ConsultaRepository consultas = mock(ConsultaRepository.class);
        EvaluacionRepository evaluaciones = mock(EvaluacionRepository.class);
        SiniestroRepository casos = mock(SiniestroRepository.class);
        AvisoService avisos = mock(AvisoService.class);
        CasoExtraService svc = new CasoExtraService(consultas, evaluaciones, casos, avisos);
        when(casos.findById("s1")).thenReturn(Optional.of(caso()));
        when(consultas.save(any())).thenAnswer(i -> i.getArgument(0));
        when(evaluaciones.save(any())).thenAnswer(i -> i.getArgument(0));
        when(consultas.findBySiniestroIdOrderByIdDesc("s1")).thenReturn(List.of());
        assertTrue(svc.listarConsultas("s1").isEmpty());
        estado(400, () -> svc.preguntar("s1", new ConsultaRequest("hola")));
        estado(404, () -> svc.preguntar("otro", new ConsultaRequest("Consulta válida")));
        Consulta pregunta = svc.preguntar("s1", new ConsultaRequest(" ¿Qué sigue? "));
        assertEquals("¿Qué sigue?", pregunta.getPregunta());
        verify(avisos).crear(any(), eq("l1"), contains("consulta"));
        estado(400, () -> svc.responder("c1", new ConsultaRequest("no")));
        estado(404, () -> svc.responder("c1", new ConsultaRequest("Respuesta completa")));
        when(consultas.findById("c1")).thenReturn(Optional.of(pregunta));
        Consulta respuesta = svc.responder("c1", new ConsultaRequest(" Respuesta completa "));
        assertEquals("Respuesta completa", respuesta.getRespuesta());
        verify(avisos).crear(any(), eq("a1"), contains("consulta"));
        estado(400, () -> svc.responder("c1", new ConsultaRequest("Otra respuesta")));
        estado(404, () -> svc.obtenerEvaluacion("s1"));
        estado(400, () -> svc.evaluar("s1", new EvaluacionRequest(0, "")));
        Siniestro abierto = caso(); abierto.setEtapa("EVALUACION");
        when(casos.findById("s1")).thenReturn(Optional.of(abierto));
        estado(400, () -> svc.evaluar("s1", new EvaluacionRequest(5, "")));
        when(casos.findById("s1")).thenReturn(Optional.of(caso()));
        Evaluacion evaluacion = svc.evaluar("s1", new EvaluacionRequest(4, " Muy bien "));
        assertEquals(4, evaluacion.getNota());
        assertEquals("Muy bien", evaluacion.getComentario());
        when(evaluaciones.findBySiniestroId("s1")).thenReturn(Optional.of(evaluacion));
        assertSame(evaluacion, svc.obtenerEvaluacion("s1"));
        assertEquals(5, svc.evaluar("s1", new EvaluacionRequest(5, null)).getNota());
    }
}
