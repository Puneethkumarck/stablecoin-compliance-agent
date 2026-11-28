package dev.stablecoin.agent.answering;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;

@SpringBootTest
class AnsweringApplicationIT {

    @Autowired
    private ApplicationContext context;

    @Test
    void shouldStartApplicationContext() {
        assertThat(context.getBeansOfType(AnsweringApplication.class)).hasSize(1);
    }
}
