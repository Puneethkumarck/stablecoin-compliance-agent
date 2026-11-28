package dev.stablecoin.agent.ingester;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;

@SpringBootTest
class IngesterApplicationIT {

    @Autowired
    private ApplicationContext context;

    @Test
    void shouldStartApplicationContext() {
        assertThat(context.getBeansOfType(IngesterApplication.class)).hasSize(1);
    }
}
