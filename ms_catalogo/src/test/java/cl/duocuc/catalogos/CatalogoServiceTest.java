package cl.duocuc.catalogos;

import cl.duocuc.catalogos.dto.CompaniaRequest;
import cl.duocuc.catalogos.dto.TipoSiniestroRequest;
import cl.duocuc.catalogos.dto.TipoSiniestroResponse;
import cl.duocuc.catalogos.model.Compania;
import cl.duocuc.catalogos.repository.CompaniaRepository;
import cl.duocuc.catalogos.repository.TipoSiniestroRepository;
import cl.duocuc.catalogos.service.CatalogoService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class CatalogoServiceTest {

    private CompaniaRepository companias;
    private TipoSiniestroRepository tipos;
    private CatalogoService servicio;

    @BeforeEach
    void preparar() {
        companias = mock(CompaniaRepository.class);
        tipos = mock(TipoSiniestroRepository.class);
        servicio = new CatalogoService(companias, tipos);
        when(companias.save(any(Compania.class)))
                .thenAnswer(llamada -> llamada.getArgument(0));
    }

    @Test
    void crearCompania_generaElCodigoDesdeElNombre() {
        when(companias.existsByCodigoIgnoreCase(anyString())).thenReturn(false);

        Compania creada = servicio.crearCompania(
                new CompaniaRequest("Seguros Cordillera", 10, true));

        assertEquals("SEGUROS_CORDILLERA", creada.getCodigo());
        assertEquals("Seguros Cordillera", creada.getNombre());
    }

    @Test
    void crearCompania_quitaLasTildesDelCodigo() {
        when(companias.existsByCodigoIgnoreCase(anyString())).thenReturn(false);

        Compania creada = servicio.crearCompania(
                new CompaniaRequest("Aseguradora Patagonia Sur", 12, true));

        assertEquals("ASEGURADORA_PATAGONIA_SUR", creada.getCodigo());
    }

    @Test
    void crearCompania_conPlazoFueraDeRango_lanza400() {
        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> servicio.crearCompania(new CompaniaRequest("Seguros Litoral", 99, true)));

        assertEquals(400, error.getStatusCode().value());
        assertTrue(error.getReason().contains("plazo"));
    }

    @Test
    void crearCompania_conNombreRepetido_lanza409() {
        when(companias.existsByCodigoIgnoreCase("SEGUROS_LITORAL")).thenReturn(true);

        ResponseStatusException error = assertThrows(ResponseStatusException.class,
                () -> servicio.crearCompania(new CompaniaRequest("Seguros Litoral", 10, true)));

        assertEquals(409, error.getStatusCode().value());
    }

    @Test
    void crearTipo_guardaLosDocumentosSeparadosPorBarra() {
        when(tipos.existsByCodigoIgnoreCase(anyString())).thenReturn(false);
        when(tipos.save(any())).thenAnswer(llamada -> llamada.getArgument(0));

        TipoSiniestroResponse creado = servicio.crearTipo(new TipoSiniestroRequest(
                "Hogar rotura de caneria", false,
                List.of("Fotografias", "  ", "Boleta del gasfiter")));

        assertEquals(2, creado.documentos().size());
        assertEquals("Fotografias", creado.documentos().get(0));
    }

    @Test
    void consultasDevuelvenDatosYResponden404CuandoFaltan() {
        Compania compania = new Compania();
        compania.setCodigo("CORDILLERA");
        when(companias.findAll()).thenReturn(List.of(compania));
        when(companias.findByCodigo("CORDILLERA")).thenReturn(Optional.of(compania));
        assertEquals(List.of(compania), servicio.listarCompanias());
        assertEquals(compania, servicio.obtenerCompania("CORDILLERA"));
        assertEquals(404, assertThrows(ResponseStatusException.class,
                () -> servicio.obtenerCompania("DESCONOCIDA")).getStatusCode().value());

        cl.duocuc.catalogos.model.TipoSiniestro tipo = new cl.duocuc.catalogos.model.TipoSiniestro();
        tipo.setId("tipo-1");
        tipo.setCodigo("CHOQUE");
        tipo.setNombre("Choque");
        tipo.setEsVehiculo(true);
        tipo.setDocumentos("Fotografías|Presupuesto");
        when(tipos.findAll()).thenReturn(List.of(tipo));
        when(tipos.findByCodigo("CHOQUE")).thenReturn(Optional.of(tipo));
        assertEquals(List.of("Fotografías", "Presupuesto"), servicio.listarTipos().get(0).documentos());
        assertEquals("tipo-1", servicio.obtenerTipo("CHOQUE").id());
        assertEquals(404, assertThrows(ResponseStatusException.class,
                () -> servicio.obtenerTipo("INEXISTENTE")).getStatusCode().value());
    }

    @Test
    void crearCompaniaNormalizaNombreYAplicaValoresPorDefecto() {
        Compania creada = servicio.crearCompania(new CompaniaRequest("  Ágil & Seguros  ", 1, null));
        assertEquals("AGIL_SEGUROS", creada.getCodigo());
        assertEquals("Ágil & Seguros", creada.getNombre());
        assertTrue(creada.isActiva());
        assertEquals(1, creada.getPlazoDiasHabiles());

        Compania inactiva = servicio.crearCompania(new CompaniaRequest("Seguros Sur", 60, false));
        assertFalse(inactiva.isActiva());
        assertEquals(60, inactiva.getPlazoDiasHabiles());
        assertEquals(40, servicio.crearCompania(new CompaniaRequest("Nombre aseguradora muy extenso para verificar truncamiento del codigo", 5, true))
                .getCodigo().length());
    }

    @Test
    void crearCompaniaRechazaNombreYPlazoInvalidos() {
        for (String nombre : new String[]{null, "  ", "AB", "X".repeat(81)}) {
            assertEquals(400, assertThrows(ResponseStatusException.class,
                    () -> servicio.crearCompania(new CompaniaRequest(nombre, 10, true))).getStatusCode().value());
        }
        for (Integer plazo : new Integer[]{null, 0, 61}) {
            assertEquals(400, assertThrows(ResponseStatusException.class,
                    () -> servicio.crearCompania(new CompaniaRequest("Seguros Sur", plazo, true))).getStatusCode().value());
        }
    }

    @Test
    void crearTipoValidaDuplicadosYDocumentos() {
        when(tipos.existsByCodigoIgnoreCase("CHOQUE")).thenReturn(true);
        assertEquals(409, assertThrows(ResponseStatusException.class,
                () -> servicio.crearTipo(new TipoSiniestroRequest("Choque", true, List.of())))
                .getStatusCode().value());
        assertEquals(400, assertThrows(ResponseStatusException.class,
                () -> servicio.crearTipo(new TipoSiniestroRequest("Hogar", false, List.of("Acta|Factura"))))
                .getStatusCode().value());
        for (String nombre : new String[]{null, "AB", "X".repeat(81)}) {
            assertEquals(400, assertThrows(ResponseStatusException.class,
                    () -> servicio.crearTipo(new TipoSiniestroRequest(nombre, true, List.of())))
                    .getStatusCode().value());
        }
    }

    @Test
    void crearTipoSinDocumentosUsaListaVaciaYVehiculoPorDefecto() {
        when(tipos.save(any())).thenAnswer(llamada -> llamada.getArgument(0));
        TipoSiniestroResponse creado = servicio.crearTipo(new TipoSiniestroRequest("  Robo vehículo  ", null, null));
        assertEquals("ROBO_VEHICULO", creado.codigo());
        assertEquals("Robo vehículo", creado.nombre());
        assertTrue(creado.esVehiculo());
        assertNotNull(creado.documentos());
        assertTrue(creado.documentos().isEmpty());
    }
}
