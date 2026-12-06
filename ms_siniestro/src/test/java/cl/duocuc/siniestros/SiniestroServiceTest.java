package cl.duocuc.siniestros;

import cl.duocuc.siniestros.client.CatalogoClient;
import cl.duocuc.siniestros.client.UsuarioClient;
import cl.duocuc.siniestros.dto.AsignarRequest;
import cl.duocuc.siniestros.dto.AvanzarRequest;
import cl.duocuc.siniestros.dto.CompaniaDto;
import cl.duocuc.siniestros.dto.GestionRequest;
import cl.duocuc.siniestros.dto.RegistrarSiniestroRequest;
import cl.duocuc.siniestros.dto.SiniestroResponse;
import cl.duocuc.siniestros.dto.TipoSiniestroDto;
import cl.duocuc.siniestros.dto.UsuarioDto;
import cl.duocuc.siniestros.model.Siniestro;
import cl.duocuc.siniestros.model.Gestion;
import cl.duocuc.siniestros.repository.GestionRepository;
import cl.duocuc.siniestros.repository.SiniestroRepository;
import cl.duocuc.siniestros.service.AvisoService;
import cl.duocuc.siniestros.service.SiniestroService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.eq;

class SiniestroServiceTest {

    private SiniestroRepository siniestros;
    private CatalogoClient catalogos;
    private UsuarioClient usuarios;
    private SiniestroService servicio;

    @BeforeEach
    void preparar() {
        siniestros = mock(SiniestroRepository.class);
        catalogos = mock(CatalogoClient.class);
        usuarios = mock(UsuarioClient.class);
        servicio = new SiniestroService(
                siniestros, mock(GestionRepository.class), catalogos, usuarios,
                mock(AvisoService.class));

        when(siniestros.save(any(Siniestro.class)))
                .thenAnswer(llamada -> {
                    Siniestro guardado = llamada.getArgument(0);
                    if (guardado.getId() == null) {
                        guardado.setId("1");
                    }
                    return guardado;
                });
        when(catalogos.obtenerCompania(anyString()))
                .thenReturn(new CompaniaDto("1", "CORDILLERA", "Seguros Cordillera", true, 10));
        when(catalogos.obtenerTipo(anyString()))
                .thenReturn(new TipoSiniestroDto("1", "CHOQUE", "Vehiculo choque", true, List.of()));
        when(usuarios.obtener(anyString()))
                .thenReturn(new UsuarioDto("1", "Camila Rojas Fuentes", "crojas@correo.cl",
                        "15.842.371-5", null, "1", "Asegurado", null));
    }

    private Siniestro casoRecibido() {
        Siniestro caso = new Siniestro();
        caso.setId("1");
        caso.setNumero("SIN-26-004861");
        caso.setAseguradoId("1");
        caso.setCompaniaCodigo("CORDILLERA");
        caso.setTipoCodigo("CHOQUE");
        caso.setFechaOcurrencia("10-11-2026");
        caso.setFechaReporte("12-11-2026");
        caso.setComuna("Quilicura");
        caso.setDescripcion("Colision leve");
        caso.setHuboTerceros(false);
        caso.setEtapa("RECIBIDO");
        caso.setUltimaActualizacion("12-11-2026 10:00");
        return caso;
    }

    @Test
    void registrar_generaElNumeroDelSiniestro() {
        SiniestroResponse nuevo = servicio.registrar(new RegistrarSiniestroRequest(
                "1", "CORDILLERA", "CHOQUE", "10-11-2026",
                "Quilicura", "Colision en el estacionamiento", false));

        assertTrue(nuevo.numero().startsWith("SIN-"));
        assertEquals("RECIBIDO", nuevo.etapa());
    }

    @Test
    void registrar_conCompaniaInactiva_lanza400() {
        when(catalogos.obtenerCompania("PROTEGE"))
                .thenReturn(new CompaniaDto("5", "PROTEGE", "Protege Seguros", false, 12));

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> servicio.registrar(new RegistrarSiniestroRequest(
                        "1", "PROTEGE", "CHOQUE", "10-11-2026",
                        "Maipu", "Dano por agua", false)));

        assertEquals(400, error.getStatusCode().value());
        assertTrue(error.getReason().contains("no esta disponible")
                || error.getReason().contains("no está disponible"));
    }

    @Test
    void asignar_aLiquidadorDeOtraArea_lanza400() {
        when(siniestros.findById("1")).thenReturn(Optional.of(casoRecibido()));
        when(usuarios.obtener("11")).thenReturn(new UsuarioDto("11", "Pedro C. Rivas",
                "privas@segurosbpo.cl", "", "HOGAR", "2", "Liquidador", null));

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> servicio.asignar("1", new AsignarRequest("11")));

        assertEquals(400, error.getStatusCode().value());
    }

    @Test
    void asignar_aLiquidadorDelAreaCorrecta_dejaElCasoEnEvaluacion() {
        when(siniestros.findById("1")).thenReturn(Optional.of(casoRecibido()));
        when(usuarios.obtener("9")).thenReturn(new UsuarioDto("9", "Maria P. Lagos",
                "mlagos@segurosbpo.cl", "", "VEHICULOS", "2", "Liquidador", null));

        SiniestroResponse asignado = servicio.asignar("1", new AsignarRequest("9"));

        assertEquals("EVALUACION", asignado.etapa());
        assertEquals("9", asignado.liquidadorId());
    }

    @Test
    void avanzar_haciaElCierreSinMensaje_lanza400() {
        Siniestro enLiquidacion = casoRecibido();
        enLiquidacion.setEtapa("LIQUIDACION");
        when(siniestros.findById("1")).thenReturn(Optional.of(enLiquidacion));

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> servicio.avanzar("1", new AvanzarRequest("", "")));

        assertEquals(400, error.getStatusCode().value());
    }

    @Test void listasFiltranPorPropietarioYEstado() {
        when(siniestros.findByAseguradoIdOrderByIdDesc("1")).thenReturn(List.of(casoRecibido()));
        when(siniestros.findByLiquidadorIdAndArchivadoFalseOrderByIdDesc("9")).thenReturn(List.of(casoRecibido()));
        when(siniestros.findByLiquidadorIdAndArchivadoTrueOrderByIdDesc("9")).thenReturn(List.of());
        when(siniestros.findByLiquidadorIdIsNullAndEtapaOrderByIdAsc("RECIBIDO")).thenReturn(List.of(casoRecibido()));
        assertEquals(1, servicio.listarPorAsegurado("1").size());
        assertEquals(1, servicio.listarPorLiquidador("9").size());
        assertTrue(servicio.listarArchivados("9").isEmpty());
        assertEquals(1, servicio.listarSinAsignar().size());
    }

    @Test void archivarSoloPermiteCasosCerradosYRestaurar() {
        Siniestro caso = casoRecibido();
        when(siniestros.findById("1")).thenReturn(Optional.of(caso));
        assertEquals(400, assertThrows(ResponseStatusException.class, () -> servicio.archivar("1", true)).getStatusCode().value());
        caso.setEtapa("CERRADO");
        assertEquals("CERRADO", servicio.archivar("1", true).etapa());
        assertTrue(caso.isArchivado());
        servicio.archivar("1", false);
        assertFalse(caso.isArchivado());
        verify(siniestros, times(2)).save(caso);
    }

    @Test void desistirValidaMotivoYCierraElCaso() {
        Siniestro caso = casoRecibido();
        when(siniestros.findById("1")).thenReturn(Optional.of(caso));
        assertEquals(400, assertThrows(ResponseStatusException.class, () -> servicio.desistir("1", " ")).getStatusCode().value());
        assertEquals("CERRADO", servicio.desistir("1", " Cambio de opinión ").etapa());
        assertEquals("Desistido", caso.getResultadoCierre());
        assertEquals("Cambio de opinión", caso.getMensajeCierre());
        assertEquals(400, assertThrows(ResponseStatusException.class, () -> servicio.desistir("1", "otra vez")).getStatusCode().value());
    }

    @Test void descripcionSoloPuedeEditarCasoRecibido() {
        Siniestro caso = casoRecibido();
        when(siniestros.findById("1")).thenReturn(Optional.of(caso));
        assertEquals(400, assertThrows(ResponseStatusException.class, () -> servicio.actualizarDescripcion("1", " ")).getStatusCode().value());
        assertEquals("Nueva descripción", servicio.actualizarDescripcion("1", " Nueva descripción ").descripcion());
        caso.setEtapa("EVALUACION");
        assertEquals(400, assertThrows(ResponseStatusException.class, () -> servicio.actualizarDescripcion("1", "cambio")).getStatusCode().value());
    }

    @Test void disponiblesSoloMuestraAreaDelLiquidador() {
        Siniestro vehiculo = casoRecibido();
        Siniestro hogar = casoRecibido(); hogar.setId("2"); hogar.setTipoCodigo("HOGAR");
        when(siniestros.findByLiquidadorIdIsNullAndEtapaOrderByIdAsc("RECIBIDO")).thenReturn(List.of(vehiculo, hogar));
        when(usuarios.obtener("9")).thenReturn(new UsuarioDto("9", "María", "m@x.cl", "", "VEHICULOS", "2", "Liquidador", null));
        when(catalogos.obtenerTipo("HOGAR")).thenReturn(new TipoSiniestroDto("2", "HOGAR", "Casa", false, List.of()));
        assertEquals("1", servicio.listarDisponibles("9").getFirst().id());
        assertEquals(1, servicio.listarDisponibles("9").size());
        when(usuarios.obtener("9")).thenReturn(null);
        assertEquals(400, assertThrows(ResponseStatusException.class, () -> servicio.listarDisponibles("9")).getStatusCode().value());
    }

    @Test void tomarRechazaCasoYaAsignado() {
        Siniestro caso = casoRecibido(); caso.setLiquidadorId("9");
        when(siniestros.findById("1")).thenReturn(Optional.of(caso));
        assertEquals(400, assertThrows(ResponseStatusException.class, () -> servicio.tomar("1", "11")).getStatusCode().value());
    }

    @Test void cargaCuentaAbiertosYCerrados() {
        Siniestro abierto = casoRecibido(); abierto.setLiquidadorId("9");
        Siniestro cerrado = casoRecibido(); cerrado.setId("2"); cerrado.setLiquidadorId("9"); cerrado.setEtapa("CERRADO");
        when(siniestros.findAll()).thenReturn(List.of(abierto, cerrado, casoRecibido()));
        when(usuarios.obtener("9")).thenReturn(new UsuarioDto("9", "María", "m@x.cl", "", "VEHICULOS", "2", "Liquidador", null));
        var carga = servicio.carga();
        assertEquals(1, carga.size());
        assertEquals(1, carga.getFirst().abiertos());
        assertEquals(1, carga.getFirst().cerrados());
    }

    @Test void avanzarRecorreEtapasYCierraConResultado() {
        Siniestro caso = casoRecibido();
        when(siniestros.findById("1")).thenReturn(Optional.of(caso));
        assertEquals("EVALUACION", servicio.avanzar("1", new AvanzarRequest(null, null)).etapa());
        assertEquals("LIQUIDACION", servicio.avanzar("1", new AvanzarRequest(null, null)).etapa());
        assertEquals("CERRADO", servicio.avanzar("1", new AvanzarRequest(" Aprobado ", " Pagado ")).etapa());
        assertEquals("Aprobado", caso.getResultadoCierre());
        assertEquals("Pagado", caso.getMensajeCierre());
        assertEquals(400, assertThrows(ResponseStatusException.class, () -> servicio.avanzar("1", new AvanzarRequest("x", "y"))).getStatusCode().value());
    }

    @Test void gestionesValidanCasoYDescripcion() {
        when(siniestros.findById("1")).thenReturn(Optional.of(casoRecibido()));
        GestionRepository gestiones = mock(GestionRepository.class);
        SiniestroService svc = new SiniestroService(siniestros, gestiones, catalogos, usuarios, mock(AvisoService.class));
        when(gestiones.save(any())).thenAnswer(i -> i.getArgument(0));
        when(gestiones.findBySiniestroIdOrderByIdAsc("1")).thenReturn(List.of());
        assertTrue(svc.listarGestiones("1").isEmpty());
        assertEquals(400, assertThrows(ResponseStatusException.class, () -> svc.agregarGestion("1", new GestionRequest("", " ", true))).getStatusCode().value());
        Gestion g = svc.agregarGestion("1", new GestionRequest("", " Revisado ", null));
        assertEquals("Equipo liquidador", g.getResponsable());
        assertEquals("Revisado", g.getDescripcion());
        assertTrue(g.isVisibleAsegurado());
        assertEquals(404, assertThrows(ResponseStatusException.class, () -> svc.listarGestiones("otro")).getStatusCode().value());
    }
}
