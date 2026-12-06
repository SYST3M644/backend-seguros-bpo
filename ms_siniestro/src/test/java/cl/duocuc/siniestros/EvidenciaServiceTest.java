package cl.duocuc.siniestros;

import cl.duocuc.siniestros.model.*;
import cl.duocuc.siniestros.repository.*;
import cl.duocuc.siniestros.service.*;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.context.request.RequestContextHolder;
import org.springframework.web.context.request.ServletRequestAttributes;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class EvidenciaServiceTest {
    EvidenciaRepository evidencias = mock(EvidenciaRepository.class);
    SiniestroRepository casos = mock(SiniestroRepository.class);
    ArchivoService archivos = mock(ArchivoService.class);
    ArchivoEvidenciaRepository contenidos = mock(ArchivoEvidenciaRepository.class);
    SolicitudRepository solicitudes = mock(SolicitudRepository.class);
    AvisoService avisos = mock(AvisoService.class);
    EvidenciaService svc = new EvidenciaService(evidencias, casos, archivos, contenidos, solicitudes, avisos);

    @BeforeEach void contexto() {
        RequestContextHolder.setRequestAttributes(new ServletRequestAttributes(new MockHttpServletRequest()));
    }
    @AfterEach void limpiar() { RequestContextHolder.resetRequestAttributes(); }

    private void estado(int esperado, Runnable accion) {
        assertEquals(esperado, assertThrows(ResponseStatusException.class, accion::run).getStatusCode().value());
    }

    @Test void guardarPersisteMetadatosYContenidoYAvisaAlLiquidador() {
        Siniestro caso = new Siniestro(); caso.setId("s1"); caso.setLiquidadorId("l1");
        Solicitud solicitud = new Solicitud(); solicitud.setTipoDocumento("Cédula"); solicitud.setEstado("PENDIENTE");
        when(casos.existsById("s1")).thenReturn(true);
        when(casos.findById("s1")).thenReturn(Optional.of(caso));
        when(solicitudes.findBySiniestroIdOrderByIdDesc("s1")).thenReturn(List.of(solicitud));
        when(evidencias.save(any())).thenAnswer(i -> { Evidencia e = i.getArgument(0); e.setId("e1"); return e; });
        when(archivos.leer(any())).thenReturn(new byte[]{1,2,3});
        when(archivos.extensionDe("application/pdf")).thenReturn(".pdf");
        var archivo = new MockMultipartFile("archivo", "cedula.pdf", "application/pdf", new byte[]{1,2,3});
        var respuesta = svc.guardar("s1", " Cédula ", null, archivo);
        assertEquals("e1", respuesta.id());
        assertEquals("Cédula", respuesta.tipoDocumento());
        assertEquals("Asegurado", respuesta.subidoPor());
        assertTrue(respuesta.archivoUrl().contains("e1"));
        var captor = org.mockito.ArgumentCaptor.forClass(ArchivoEvidencia.class);
        verify(contenidos).save(captor.capture());
        assertArrayEquals(new byte[]{1,2,3}, captor.getValue().getContenido());
        assertEquals("RECIBIDA", solicitud.getEstado());
        verify(solicitudes).save(solicitud);
        verify(avisos).crear(eq(caso), eq("l1"), contains("Cédula"));
    }

    @Test void listarLeerMimeYEliminarEvidencias() {
        when(casos.existsById("s1")).thenReturn(true);
        Evidencia e = new Evidencia(); e.setId("e1"); e.setSiniestroId("s1"); e.setMime("image/png");
        when(evidencias.findBySiniestroIdOrderByIdDesc("s1")).thenReturn(List.of(e));
        when(evidencias.findById("e1")).thenReturn(Optional.of(e));
        ArchivoEvidencia contenido = new ArchivoEvidencia(); contenido.setContenido(new byte[]{4});
        when(contenidos.findById("e1")).thenReturn(Optional.of(contenido));
        assertEquals(1, svc.listar("s1").size());
        assertArrayEquals(new byte[]{4}, svc.leerArchivo("e1"));
        assertEquals("image/png", svc.mimeDe("e1"));
        svc.eliminar("e1");
        verify(contenidos).deleteById("e1");
        verify(evidencias).delete(e);
        estado(404, () -> svc.listar("otro"));
        estado(404, () -> svc.leerArchivo("otro"));
        estado(404, () -> svc.mimeDe("otro"));
        estado(404, () -> svc.eliminar("otro"));
    }

    @Test void guardarRechazaTipoVacioYLimiteDeArchivos() {
        when(casos.existsById("s1")).thenReturn(true);
        var archivo = new MockMultipartFile("archivo", "x.pdf", "application/pdf", new byte[]{1});
        estado(400, () -> svc.guardar("s1", " ", "a1", archivo));
        when(evidencias.countBySiniestroId("s1")).thenReturn(15L);
        estado(400, () -> svc.guardar("s1", "Factura", "a1", archivo));
        verify(archivos, never()).leer(any());
    }
}
