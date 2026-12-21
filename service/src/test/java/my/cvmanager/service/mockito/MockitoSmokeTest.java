package my.cvmanager.service.mockito;

import org.junit.jupiter.api.Test;
import org.mockito.Mockito;

import static org.junit.jupiter.api.Assertions.assertNotNull;

class MockitoSmokeTest {

    interface TestRepository {
        String find();
    }

    @Test
    void shouldCreateMock() {
        TestRepository repository =
                Mockito.mock(TestRepository.class);

        assertNotNull(repository);
    }
}