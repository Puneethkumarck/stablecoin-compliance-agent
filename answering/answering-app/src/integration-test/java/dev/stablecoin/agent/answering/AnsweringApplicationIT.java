package dev.stablecoin.agent.answering;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationContext;

class AnsweringApplicationIT extends FullContextIntegrationTest {

    @Autowired
    private ApplicationContext context;

    @Test
    void shouldStartApplicationContext() {
        assertThat(context.getBeansOfType(AnsweringApplication.class)).hasSize(1);
    }
}
