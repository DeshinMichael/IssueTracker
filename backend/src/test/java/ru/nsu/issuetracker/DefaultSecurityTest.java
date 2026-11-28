package ru.nsu.issuetracker;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;
import ru.nsu.issuetracker.security.local.LocalUserInitializer;
import ru.nsu.issuetracker.security.local.LocalUserProperties;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = "spring.config.import=")
@Import(LocalModeTest.Probe.class)
class DefaultSecurityTest extends PostgresTestSupport {
    @Autowired WebApplicationContext context;
    @Autowired LocalUserProperties properties;

    @Test
    void defaultConfigurationDoesNotExposeApiOrSeedUser() throws Exception {
        assertThat(properties.enabled()).isFalse();
        assertThat(context.getBeansOfType(LocalUserInitializer.class)).isEmpty();
        MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build()
                .perform(get("/api/probe"))
                .andExpect(status().isUnauthorized());
    }
}
