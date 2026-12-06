plugins {
    `java-library`
    id("com.github.johnrengelman.shadow") version "8.1.1"
}

// StarRealm Velocity 跨服代理插件：在代理层转发国家/阵营快照与占领增量，
// 让多后端服务器共享同一份权威状态视图。compileOnly Velocity API，由代理运行时提供。
group = "com.chaos.nation"
version = "1.0.0"

repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/") { name = "papermc" }
}

dependencies {
    compileOnly("com.velocitypowered:velocity-api:3.4.0")
    annotationProcessor("com.velocitypowered:velocity-api:3.4.0")

    // PurpurFlow 合并：代理侧状态补偿组件依赖 com.purpurflow.common.*。
    // velocity-proxy 为独立构建，用文件依赖引用主工程已构建的 common-protocol jar。
    compileOnly(files("../common-protocol/build/libs/common-protocol-0.1.0-SNAPSHOT.jar"))
    // 鲸鲸宠物：VC 端兑换码账本依赖 nation-core 的 WhaleCodeBook/WhaleRedeemCode。
    compileOnly(files("../nation-core/build/libs/nation-core-0.1.0-SNAPSHOT.jar"))

    testImplementation("org.junit.jupiter:junit-jupiter:5.11.4")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher:1.11.4")
    testImplementation("org.assertj:assertj-core:3.26.3")
}

java {
    toolchain { languageVersion.set(JavaLanguageVersion.of(21)) }
}

tasks.withType<JavaCompile>().configureEach { options.encoding = "UTF-8" }
tasks.withType<Test>().configureEach { useJUnitPlatform() }

tasks.named<com.github.jengelman.gradle.plugins.shadow.tasks.ShadowJar>("shadowJar") {
    archiveBaseName.set("starrealm-velocity")
    archiveClassifier.set("")
    archiveVersion.set("")
    // 把 common-protocol（含合并进来的 com.purpurflow.common）打进代理 jar，
    // 否则 Velocity 运行时加载 VelocityFlowPlugin 会 NoClassDefFoundError。
    from(zipTree("../common-protocol/build/libs/common-protocol-0.1.0-SNAPSHOT.jar"))
    from(zipTree("../nation-core/build/libs/nation-core-0.1.0-SNAPSHOT.jar"))
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE
    exclude("META-INF/*.SF", "META-INF/*.DSA", "META-INF/*.RSA")
}

tasks.withType<Jar>().configureEach { duplicatesStrategy = DuplicatesStrategy.EXCLUDE }
tasks.named<Jar>("jar") { archiveClassifier.set("thin") }
tasks.named("build") { dependsOn(tasks.named("shadowJar")) }
