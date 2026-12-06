package cl.duocuc.catalogos;

import cl.duocuc.catalogos.config.DatosGeograficos;
import cl.duocuc.catalogos.config.DatosIniciales;
import cl.duocuc.catalogos.model.Compania;
import cl.duocuc.catalogos.model.Comuna;
import cl.duocuc.catalogos.model.Region;
import cl.duocuc.catalogos.model.TipoSiniestro;
import cl.duocuc.catalogos.repository.CompaniaRepository;
import cl.duocuc.catalogos.repository.ComunaRepository;
import cl.duocuc.catalogos.repository.RegionRepository;
import cl.duocuc.catalogos.repository.TipoSiniestroRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DatosInicialesTest {
    @Test
    void cargaCompaniasYTiposConSusAtributosDeNegocio() {
        CompaniaRepository companias = mock(CompaniaRepository.class);
        TipoSiniestroRepository tipos = mock(TipoSiniestroRepository.class);
        new DatosIniciales(companias, tipos).run();

        ArgumentCaptor<Iterable<Compania>> captorCompanias = ArgumentCaptor.forClass(Iterable.class);
        ArgumentCaptor<Iterable<TipoSiniestro>> captorTipos = ArgumentCaptor.forClass(Iterable.class);
        verify(companias).saveAll(captorCompanias.capture());
        verify(tipos).saveAll(captorTipos.capture());
        List<Compania> listaCompanias = new ArrayList<>();
        captorCompanias.getValue().forEach(listaCompanias::add);
        List<TipoSiniestro> listaTipos = new ArrayList<>();
        captorTipos.getValue().forEach(listaTipos::add);
        assertEquals(5, listaCompanias.size());
        assertEquals("CORDILLERA", listaCompanias.get(0).getCodigo());
        assertEquals(10, listaCompanias.get(0).getPlazoDiasHabiles());
        assertFalse(listaCompanias.get(4).isActiva());
        assertEquals(6, listaTipos.size());
        assertTrue(listaTipos.get(0).isEsVehiculo());
        assertFalse(listaTipos.get(3).isEsVehiculo());
        assertEquals(3, listaTipos.get(3).getDocumentos().split("\\|").length);
    }

    @Test
    void conservaDatosExistentesDeCadaCatalogo() {
        CompaniaRepository companias = mock(CompaniaRepository.class);
        TipoSiniestroRepository tipos = mock(TipoSiniestroRepository.class);
        when(companias.count()).thenReturn(2L);
        when(tipos.count()).thenReturn(1L);
        new DatosIniciales(companias, tipos).run();
        verify(companias, never()).saveAll(any());
        verify(tipos, never()).saveAll(any());
    }

    @Test
    void cargaRegionesOrdenadasYComunasVinculadas() {
        RegionRepository regiones = mock(RegionRepository.class);
        ComunaRepository comunas = mock(ComunaRepository.class);
        new DatosGeograficos(regiones, comunas).run();

        ArgumentCaptor<Iterable<Region>> captorRegiones = ArgumentCaptor.forClass(Iterable.class);
        ArgumentCaptor<Iterable<Comuna>> captorComunas = ArgumentCaptor.forClass(Iterable.class);
        verify(regiones).saveAll(captorRegiones.capture());
        verify(comunas).saveAll(captorComunas.capture());
        List<Region> listaRegiones = new ArrayList<>();
        captorRegiones.getValue().forEach(listaRegiones::add);
        List<Comuna> listaComunas = new ArrayList<>();
        captorComunas.getValue().forEach(listaComunas::add);
        assertEquals(16, listaRegiones.size());
        assertEquals("ARICA", listaRegiones.get(0).getCodigo());
        assertEquals(1, listaRegiones.get(0).getOrden());
        assertEquals("MAGALLANES", listaRegiones.get(15).getCodigo());
        assertEquals(16, listaRegiones.get(15).getOrden());
        assertTrue(listaComunas.stream().anyMatch(c -> c.getRegionCodigo().equals("METROPOLITANA") && c.getNombre().equals("Santiago")));
        assertTrue(listaComunas.stream().anyMatch(c -> c.getRegionCodigo().equals("MAGALLANES") && c.getNombre().equals("Punta Arenas")));
    }

    @Test
    void noDuplicaGeografiaExistente() {
        RegionRepository regiones = mock(RegionRepository.class);
        ComunaRepository comunas = mock(ComunaRepository.class);
        when(regiones.count()).thenReturn(1L);
        new DatosGeograficos(regiones, comunas).run();
        verify(regiones, never()).saveAll(any());
        verify(comunas, never()).saveAll(any());
    }
}
