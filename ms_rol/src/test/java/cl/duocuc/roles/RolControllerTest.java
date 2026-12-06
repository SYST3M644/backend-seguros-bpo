package cl.duocuc.roles;

import cl.duocuc.roles.controller.RolController;
import cl.duocuc.roles.model.Rol;
import cl.duocuc.roles.service.RolService;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RolControllerTest {
    private final RolService servicio = mock(RolService.class);
    private final RolController controlador = new RolController(servicio);

    @Test
    void listarEntregaLosRolesDelServicio() {
        Rol rol = new Rol();
        rol.setNombre("Asegurado");
        when(servicio.listar()).thenReturn(List.of(rol));

        List<Rol> resultado = controlador.listar();

        assertEquals(1, resultado.size());
        assertSame(rol, resultado.get(0));
        verify(servicio).listar();
    }

    @Test
    void obtenerPasaElIdYEntregaElRol() {
        Rol rol = new Rol();
        rol.setId("2");
        when(servicio.obtener("2")).thenReturn(rol);

        assertSame(rol, controlador.obtener("2"));
        verify(servicio).obtener("2");
    }
}
