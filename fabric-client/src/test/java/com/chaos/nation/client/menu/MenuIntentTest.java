package com.chaos.nation.client.menu;

import static org.assertj.core.api.Assertions.assertThat;

import com.chaos.nation.core.menu.MenuCatalog;
import com.chaos.nation.core.menu.MenuEntry;
import java.util.List;
import org.junit.jupiter.api.Test;

class MenuIntentTest {

    @Test
    void commandEntryResolvesToSlashCommand() {
        MenuEntry list = MenuCatalog.find("f.list");
        MenuIntent intent = MenuIntent.resolve(list, List.of());
        assertThat(intent).isNotNull();
        assertThat(intent.isCommand()).isTrue();
        assertThat(intent.value()).isEqualTo("/f list");
    }

    @Test
    void commandWithValuesResolves() {
        MenuEntry create = MenuCatalog.find("f.create");
        MenuIntent intent = MenuIntent.resolve(create, List.of("StarRealm"));
        assertThat(intent.value()).isEqualTo("/f create StarRealm");
    }

    @Test
    void clientActionResolvesToAction() {
        MenuEntry settings = MenuCatalog.find("client.settings");
        MenuIntent intent = MenuIntent.resolve(settings, List.of());
        assertThat(intent.isClientAction()).isTrue();
        assertThat(intent.value()).isEqualTo("open_settings");
    }

    @Test
    void nullEntryReturnsNull() {
        assertThat(MenuIntent.resolve(null, List.of())).isNull();
    }

    @Test
    void missingValueUsesPlaceholder() {
        MenuEntry create = MenuCatalog.find("f.create");
        assertThat(MenuIntent.resolve(create, List.of()).value())
                .isEqualTo("/f create <name>");
    }
}
