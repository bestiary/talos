package ua.talos;

import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;

import static org.assertj.core.api.Assertions.assertThat;

class ModularityTests {

    @Test
    void verifiesModularMonolithBoundariesAndNoCycles() {
        ApplicationModules modules = ApplicationModules.of(TalosApplication.class);
        modules.verify();

        assertThat(modules.getModuleByName("shared")).isPresent();
        assertThat(modules.getModuleByName("iam")).isPresent();
        assertThat(modules.getModuleByName("symbology")).isPresent();
        assertThat(modules.getModuleByName("assets")).isPresent();
        assertThat(modules.getModuleByName("catalog")).isPresent();
        assertThat(modules.getModuleByName("gis")).isPresent();
        assertThat(modules.getModuleByName("bootstrap")).isPresent();
    }
}
