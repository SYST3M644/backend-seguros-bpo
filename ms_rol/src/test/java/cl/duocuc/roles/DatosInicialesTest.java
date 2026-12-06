package cl.duocuc.roles;

import cl.duocuc.roles.config.DatosIniciales;
import cl.duocuc.roles.model.Rol;
import cl.duocuc.roles.repository.RolRepository;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class DatosInicialesTest {
    private final RolRepository repositorio = mock(RolRepository.class);
    private final DatosIniciales iniciales = new DatosIniciales(repositorio);

    @Test
    void repositorioVacioRecibeLosTresRolesIniciales() throws Exception {
        when(repositorio.count()).thenReturn(0L);

        iniciales.run();

        @SuppressWarnings({"unchecked", "rawtypes"})
        ArgumentCaptor<List<Rol>> captor = ArgumentCaptor.forClass((Class) List.class);
        verify(repositorio).saveAll(captor.capture());
        assertEquals(List.of("1", "2", "3"), captor.getValue().stream().map(Rol::getId).toList());
        assertEquals(List.of("Asegurado", "Liquidador", "Analista"),
                captor.getValue().stream().map(Rol::getNombre).toList());
    }

    @Test
    void repositorioConDatosNoSeModifica() throws Exception {
        when(repositorio.count()).thenReturn(1L);

        iniciales.run();

        verify(repositorio, never()).saveAll(org.mockito.ArgumentMatchers.any());
    }
}
