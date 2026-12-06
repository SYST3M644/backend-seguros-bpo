package cl.duocuc.eurekaserver;

import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.env.Environment;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.Mockito.mockStatic;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class EurekaserverApplicationTest {
    @Autowired
    private Environment environment;

    @Test
    void iniciaComoRegistroSinRegistrarseEnOtroServidor() {
        assertNotNull(environment.getProperty("local.server.port"));
        assertEquals("eurekaserver", environment.getProperty("spring.application.name"));
        assertEquals("false", environment.getProperty("eureka.client.register-with-eureka"));
        assertEquals("false", environment.getProperty("eureka.client.fetch-registry"));
    }

    @Test
    void mainDelegaElArranqueASpringBootConSusArgumentos() {
        String[] argumentos = {"--server.port=0"};
        try (MockedStatic<SpringApplication> spring = mockStatic(SpringApplication.class)) {
            EurekaserverApplication.main(argumentos);

            spring.verify(() -> SpringApplication.run(EurekaserverApplication.class, argumentos));
        }
    }
}
