package ch.sbb.polarion.extension.interceptor_manager.model;

import ch.sbb.polarion.extension.generic.context.CurrentContextConfig;
import ch.sbb.polarion.extension.generic.context.CurrentContextExtension;
import ch.sbb.polarion.extension.generic.settings.GenericNamedSettings;
import ch.sbb.polarion.extension.generic.settings.NamedSettingsRegistry;
import ch.sbb.polarion.extension.generic.settings.SettingsService;
import ch.sbb.polarion.extension.interceptor_manager.guice.GuiceActionHooksFactory;
import ch.sbb.polarion.extension.interceptor_manager.osgi.OSGiUtils;
import ch.sbb.polarion.extension.interceptor_manager.util.HookJarUtils;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.MockedConstruction;
import org.mockito.MockedStatic;

import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockConstruction;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.when;

@ExtendWith(CurrentContextExtension.class)
@CurrentContextConfig("interceptor-manager")
class HooksRegistrySettingsTest {

    private MockedConstruction<SettingsService> settingsServiceConstruction;

    @BeforeEach
    void beforeEach() {
        // HookSettings looks up Polarion services through a new SettingsService, which needs a running platform
        settingsServiceConstruction = mockConstruction(SettingsService.class);
        NamedSettingsRegistry.INSTANCE.clear();
    }

    @AfterEach
    void afterEach() {
        NamedSettingsRegistry.INSTANCE.clear();
        settingsServiceConstruction.close();
    }

    @Test
    void refreshRegistersSettingsOfLoadedHooksOnly() {
        refreshWith(hook("FirstHook"), hook("SecondHook"));
        assertThat(registeredFeatureNames()).containsExactlyInAnyOrder("FirstHook", "SecondHook");

        refreshWith(hook("FirstHook"));
        assertThat(registeredFeatureNames()).containsExactly("FirstHook");
    }

    @Test
    void refreshReplacesSettingsOfReloadedHook() {
        refreshWith(hook("FirstHook"));
        GenericNamedSettings<?> before = NamedSettingsRegistry.INSTANCE.getByFeatureName("FirstHook");

        refreshWith(hook("FirstHook"));

        assertThat(NamedSettingsRegistry.INSTANCE.getByFeatureName("FirstHook")).isNotSameAs(before);
    }

    @Test
    void addHookRegistersItsSettings() {
        refreshWith(hook("FirstHook"));

        HooksRegistry.HOOKS.addHook(hook("AddedHook"));

        assertThat(registeredFeatureNames()).containsExactlyInAnyOrder("FirstHook", "AddedHook");
    }

    private static void refreshWith(IActionHook... hooks) {
        GuiceActionHooksFactory guiceFactory = mock(GuiceActionHooksFactory.class);
        when(guiceFactory.getActionHooks()).thenReturn(Set.of());
        try (MockedStatic<HookJarUtils> hookJarUtils = mockStatic(HookJarUtils.class);
             MockedStatic<OSGiUtils> osgiUtils = mockStatic(OSGiUtils.class);
             MockedStatic<GuiceActionHooksFactory> guice = mockStatic(GuiceActionHooksFactory.class)) {
            hookJarUtils.when(HookJarUtils::loadHooks).thenReturn(List.of(hooks));
            osgiUtils.when(() -> OSGiUtils.lookupOSGiService(IActionHook.class)).thenReturn(List.of());
            guice.when(GuiceActionHooksFactory::build).thenReturn(guiceFactory);

            HooksRegistry.HOOKS.refresh();
        }
    }

    private static IActionHook hook(String name) {
        IActionHook hook = mock(IActionHook.class);
        when(hook.getName()).thenReturn(name);
        return hook;
    }

    private static Set<String> registeredFeatureNames() {
        return NamedSettingsRegistry.INSTANCE.getAll().stream()
                .map(GenericNamedSettings::getFeatureName)
                .collect(Collectors.toSet());
    }
}
