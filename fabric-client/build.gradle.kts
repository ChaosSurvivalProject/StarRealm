plugins {
    // 保持 Loom 1.14.10：GeckoLib 5.4.3 也正是用 Loom 1.14.10 构建的。
    // Loom 会拒绝重映射「用更新 Loom 构建」的 mod；而 Loom 1.15+ 需要 JVM 25，
    // 本项目与 CI 均锁定 Java 21，故钉在 5.4.3 而非最新版。
    id("fabric-loom") version "1.14.10"
    java
}

// Fabric 1.21.1 客户端模组：仅客户端侧。
// 不要求其他玩家安装；客户端无国家规则决定权，所有操作由服务端验证。
version = "1.0.0"
group = "com.chaos.nation"

repositories {
    mavenCentral()
    // GeckoLib（Bedrock 几何 + 骨骼动画渲染库）
    maven { url = uri("https://dl.cloudsmith.io/public/geckolib3/geckolib/maven/") }
}

// 5.4.3 是最后一个用 Loom 1.14.10 构建的版本（5.4.4+ 需要 Loom 1.15/JVM 25）。
val geckolibVersion = "5.4.3"

dependencies {
    minecraft("com.mojang:minecraft:1.21.11")
    mappings("net.fabricmc:yarn:1.21.11+build.6:v2")
    modImplementation("net.fabricmc:fabric-loader:0.19.5")
    modImplementation("net.fabricmc.fabric-api:fabric-api:0.141.6+1.21.11")

    // 鲸鲸模型是 GeckoLib 格式（逐面 UV + Bedrock 骨骼动画），原版 ModelPart 表达不了。
    // 用 include 内嵌进本 mod 的 jar，玩家只需装 StarRealm 一个 mod。
    modImplementation("software.bernie.geckolib:geckolib-fabric-1.21.11:$geckolibVersion")
    include("software.bernie.geckolib:geckolib-fabric-1.21.11:$geckolibVersion")

    // 复用纯 Java 协议模块与领域层（本地构建产物，避免发布期私服）
    implementation(files("../common-protocol/build/libs/common-protocol-0.1.0-SNAPSHOT.jar"))
    implementation(files("../nation-core/build/libs/nation-core-0.1.0-SNAPSHOT.jar"))

    testImplementation("org.junit.jupiter:junit-jupiter:5.11.4")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher:1.11.4")
    testImplementation("org.assertj:assertj-core:3.26.3")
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
