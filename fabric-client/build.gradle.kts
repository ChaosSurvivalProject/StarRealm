plugins {
    // Loom 1.7.x 兼容 Gradle 8.10；如需 Loom 1.10+ 请将 Gradle Wrapper 升级至 8.12+。
    id("fabric-loom") version "1.14.10"
    java
}

// Fabric 1.21.1 客户端模组：仅客户端侧。
// 不要求其他玩家安装；客户端无国家规则决定权，所有操作由服务端验证。
version = "1.0.0"
group = "com.chaos.nation"

repositories { mavenCentral() }

dependencies {
    minecraft("com.mojang:minecraft:1.21.11")
    mappings("net.fabricmc:yarn:1.21.11+build.6:v2")
    modImplementation("net.fabricmc:fabric-loader:0.19.5")
    modImplementation("net.fabricmc.fabric-api:fabric-api:0.141.6+1.21.11")

    // 复用纯 Java 协议模块与领域层（本地构建产物，避免发布期私服）
    implementation(files("../common-protocol/build/libs/common-protocol-0.1.0-SNAPSHOT.jar"))
    implementation(files("../nation-core/build/libs/nation-core-0.1.0-SNAPSHOT.jar"))

    testImplementation("org.junit.jupiter:junit-jupiter:5.11.4")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher:1.11.4")
    testImplementation("org.assertj:assertj-core:3.27.7")
}

tasks.withType<Test>().configureEach { useJUnitPlatform() }

java {
    toolchain { languageVersion.set(JavaLanguageVersion.of(21)) }
}

tasks.withType<JavaCompile>().configureEach { options.encoding = "UTF-8" }

tasks.jar {
    archiveBaseName.set("starrealm-fabric")
    // Fabric 运行时不会解析 implementation(files(...)) 依赖：
    // 把纯 Java 协议层与领域层打进同一个 mod jar，避免 NoClassDefFoundError。
    // 这两个 jar 无外部依赖、无与主 MC 包冲突的类。
    from(zipTree("../common-protocol/build/libs/common-protocol-0.1.0-SNAPSHOT.jar"))
    from(zipTree("../nation-core/build/libs/nation-core-0.1.0-SNAPSHOT.jar"))
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE
    // 注：独立构建，先在主工程执行 gradlew :common-protocol:jar :nation-core:jar。
}
