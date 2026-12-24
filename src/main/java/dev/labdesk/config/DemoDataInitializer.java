package dev.labdesk.config;

import dev.labdesk.service.SeedService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

@Component
class DemoDataInitializer implements CommandLineRunner {
    private final SeedService seed;
    private final boolean enabled;
    private final String password;

    DemoDataInitializer(SeedService seed, @Value("${lab.demo.enabled}") boolean enabled,
                        @Value("${lab.demo.password}") String password) {
        this.seed = seed;
        this.enabled = enabled;
        this.password = password;
    }

    @Override
    public void run(String... args) {
        if (enabled) seed.initialize(password);
    }
}
