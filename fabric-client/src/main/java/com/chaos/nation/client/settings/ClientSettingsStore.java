package com.chaos.nation.client.settings;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * 客户端设置本地持久化（纯 Java，可单测）：把 {@link ClientSettings} 序列化到 config 目录。
 *
 * <p>读写失败一律静默降级（用默认设置继续运行），绝不让客户端因配置文件损坏而崩溃。</p>
 */
public final class ClientSettingsStore {
    private final Path file;

    public ClientSettingsStore(Path configDir) {
        this.file = configDir.resolve("starrealm-client-settings.properties");
    }

    public Path file() { return file; }

    /** 加载设置；文件不存在或损坏时返回新默认设置。 */
    public ClientSettings load() {
        ClientSettings s = new ClientSettings();
        try {
            if (Files.exists(file)) {
                s.load(Files.readString(file, StandardCharsets.UTF_8));
            }
        } catch (IOException | RuntimeException ignored) {
            // 降级默认
        }
        return s;
    }

    /** 保存设置；写入失败静默忽略。 */
    public void save(ClientSettings settings) {
        try {
            Path parent = file.getParent();
            if (parent != null) Files.createDirectories(parent);
            Files.writeString(file, settings.serialize(), StandardCharsets.UTF_8);
        } catch (IOException | RuntimeException ignored) {
            // 只读文件系统等场景：不持久化，内存设置仍生效
        }
    }
}
