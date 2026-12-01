plugins {
    `java-library`
}

// MySQL 持久化适配：把 nation-core 的阵营/国家状态快照落地到 V1/V2/V3 迁移定义的 MySQL 表。
// 只用 JDBC + 参数化查询（防注入），不引入 ORM。由 purpur-plugin 打包进服务端 fat jar。
dependencies {
    api(project(":nation-core"))
    implementation(libs.mysql.connector)

    testImplementation(libs.bundles.test)
}
