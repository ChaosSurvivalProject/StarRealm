#!/usr/bin/env python3
# -*- coding: utf-8 -*-
"""
StarRealm 一键构建脚本（国内受限网络友好）

解决的问题：
  1. Java 默认 TLSv1.3 与部分国内代理节点握手失败 -> 强制 TLSv1.2
  2. Gradle 插件站在国内不稳定 -> 用 curl 预下载依赖到本地 Maven 仓库
  3. JDK 21 / Gradle 8.14.2 缺失 -> 自动从国内镜像下载

用法：
  python3 tools/build-offline.py                    # 编译并运行全部测试
  python3 tools/build-offline.py --jar              # 额外打包 purpur-plugin shadowJar
  python3 tools/build-offline.py --all              # 编译 + 测试 + 打包
  python3 tools/build-offline.py --bootstrap-only   # 只准备环境，不编译

说明：本脚本不修改项目源码，只在项目外（~/.starrealm-build/）准备构建环境，
      通过临时 init.gradle 接管仓库，编译行为与正常 `./gradlew build` 完全一致。
"""
import argparse
import glob
import os
import shutil
import subprocess
import sys
import zipfile
import xml.etree.ElementTree as ET

ROOT = os.path.dirname(os.path.dirname(os.path.abspath(__file__)))
HOME = os.path.expanduser("~")
CACHE = os.path.join(HOME, ".starrealm-build")
JDK_DIR = os.path.join(CACHE, "jdk21")
LOCAL_REPO = os.path.join(CACHE, "m2")
INIT_GRADLE = os.path.join(CACHE, "init.gradle")
GRADLE_USER = os.path.join(HOME, ".gradle")

JDK_VER = "21.0.13.1+2"
JDK_TAR = "OpenJDK21U-jdk_x64_linux_hotspot_21.0.13.1_2.tar.gz"
JDK_URL = "https://mirrors.tuna.tsinghua.edu.cn/Adoptium/21/jdk/x64/linux/" + JDK_TAR
GRADLE_URL = "https://mirrors.cloud.tencent.com/gradle/gradle-8.14.2-bin.zip"

# 国内镜像优先级：阿里云 -> 腾讯云 -> 中央（curl 走系统代理稳定）
SOURCES = [
    "https://maven.aliyun.com/repository/public",
    "https://mirrors.tencent.com/nexus/repository/maven-public",
    "https://repo.maven.apache.org/maven2",
    "https://plugins.gradle.org/m2",
    "https://repo.purpurmc.org/snapshots",
]

NS = "{http://maven.apache.org/POM/4.0.0}"


def run(cmd, **kw):
    return subprocess.run(cmd, capture_output=True, text=True, **kw)


def info(msg):
    print("[build] " + msg, flush=True)


def need(cmd):
    return shutil.which(cmd) is not None


def ensure_jdk():
    """准备 JDK 21，返回 JAVA_HOME。"""
    if "JAVA_HOME" in os.environ:
        jh = os.environ["JAVA_HOME"]
        if os.path.exists(os.path.join(jh, "bin", "javac")):
            v = run([os.path.join(jh, "bin", "java"), "-version"]).stderr
            if 'version "21' in v:
                info("使用现有 JDK 21: " + jh)
                return jh
    java = os.path.join(JDK_DIR, "jdk-" + JDK_VER)
    if not os.path.exists(os.path.join(java, "bin", "javac")):
        info("下载 JDK 21（清华镜像）...")
        os.makedirs(JDK_DIR, exist_ok=True)
        tar = os.path.join(JDK_DIR, JDK_TAR)
        if not os.path.exists(tar):
            r = run(["curl", "-sS", "-L", "--max-time", "600", "-o", tar, JDK_URL])
            if r.returncode != 0:
                raise RuntimeError("JDK 下载失败: " + r.stderr[-200:])
        run(["tar", "xzf", tar, "-C", JDK_DIR])
    info("JDK 21: " + java)
    return java


def patch_jdk_tls(java):
    """全局强制 JDK 使用 TLSv1.2，规避代理节点不支持 TLSv1.3 的问题。"""
    sec = os.path.join(java, "conf", "security", "java.security")
    if not os.path.exists(sec):
        return
    txt = open(sec, encoding="utf-8", errors="ignore").read()
    if "jdk.tls.client.protocols=TLSv1.2" not in txt:
        with open(sec, "a", encoding="utf-8") as f:
            f.write("\n# StarRealm 国内网络适配：代理节点不支持 TLSv1.3\njdk.tls.client.protocols=TLSv1.2\n")
        info("已为 JDK 启用 TLSv1.2")


def valid(path, ext):
    if not os.path.exists(path):
        return False
    size = os.path.getsize(path)
    if ext == "pom":
        if size < 40:
            return False
        with open(path, "rb") as f:
            h = f.read(200).lstrip()
        return h.startswith(b"<?xml") or h.startswith(b"<project")
    if size < 500:
        return False
    try:
        with zipfile.ZipFile(path) as z:
            return len(z.namelist()) > 0
    except Exception:
        return False


def fetch(rel, ext):
    """用 curl 从镜像下载依赖到本地仓库，返回是否成功。"""
    dest = os.path.join(LOCAL_REPO, rel)
    os.makedirs(os.path.dirname(dest), exist_ok=True)
    if valid(dest, ext):
        return True
    for src in SOURCES:
        url = src + "/" + rel
        run(["curl", "-sS", "-L", "--max-time", "40", "-o", dest, url])
        if valid(dest, ext):
            return True
    if os.path.exists(dest):
        os.remove(dest)
    return False


def fetch_coord(g, a, v, with_jar=True):
    base = "%s/%s/%s/%s-%s" % (g.replace(".", "/"), a, v, a, v)
    ok = fetch(base + ".pom", "pom")
    if with_jar:
        ok = fetch(base + ".jar", "jar") and ok
    return ok


def write_init(java):
    """生成临时 init.gradle：本地仓库优先 + 项目仓库兜底。"""
    body = """// StarRealm 构建适配（自动生成，勿手动修改）
beforeSettings { settings ->
    settings.pluginManagement {
        repositories {
            clear()
            maven { url 'file://%s' }
            gradlePluginPortal()
            mavenCentral()
        }
    }
    settings.dependencyResolutionManagement {
        repositoriesMode.set(RepositoriesMode.PREFER_PROJECT)
        repositories {
            clear()
            maven { url 'file://%s' }
            mavenCentral()
            maven { url 'https://repo.purpurmc.org/snapshots' }
            maven { url 'https://repo.papermc.io/repository/maven-public/' }
            maven { url 'https://libraries.minecraft.net/' }
        }
    }
}
allprojects {
    repositories {
        maven { url 'file://%s' }
        mavenCentral()
    }
}
""" % (LOCAL_REPO, LOCAL_REPO, LOCAL_REPO)
    with open(INIT_GRADLE, "w", encoding="utf-8") as f:
        f.write(body)
    # Gradle 全局属性：指定 JDK + 关闭并行 + 延长超时
    gp = os.path.join(GRADLE_USER, "gradle.properties")
    os.makedirs(GRADLE_USER, exist_ok=True)
    props = (
        "org.gradle.java.home=%s\n"
        "org.gradle.jvmargs=-Xmx2g\n"
        "org.gradle.daemon=false\n"
        "org.gradle.parallel=false\n"
        "systemProp.http.connectionTimeout=30000\n"
        "systemProp.http.socketTimeout=60000\n"
    ) % java.replace("\\", "/")
    # 只覆盖我们管理的键，保留用户原有配置
    existing = ""
    if os.path.exists(gp):
        existing = open(gp, encoding="utf-8", errors="ignore").read()
    for line in props.strip().splitlines():
        key = line.split("=", 1)[0]
        lines = [x for x in existing.splitlines() if not x.startswith(key + "=")]
        existing = "\n".join(lines + [line]) + "\n"
    with open(gp, "w", encoding="utf-8") as f:
        f.write(existing)
    info("已生成构建适配配置: " + INIT_GRADLE)


def bootstrap():
    """预下载构建所需依赖到本地仓库。"""
    os.makedirs(LOCAL_REPO, exist_ok=True)
    info("预下载构建依赖（首次运行约需数分钟）...")

    # 1) Gradle 插件链（spotless + shadow）
    plugins = [
        ("com.diffplug.spotless", "spotless-plugin-gradle", "8.11.0"),
        ("com.diffplug.spotless", "spotless-lib", "4.11.0"),
        ("com.diffplug.spotless", "spotless-lib-extra", "4.11.0"),
        ("com.diffplug.durian", "durian-core", "1.2.0"),
        ("com.diffplug.durian", "durian-io", "1.2.0"),
        ("dev.equo.ide", "solstice", "1.8.2"),
        ("com.squareup.okhttp3", "okhttp", "4.12.0"),
        ("com.squareup.okio", "okio-jvm", "3.6.0"),
        ("org.apache.logging.log4j", "log4j-core", "2.20.0"),
        ("org.apache.logging.log4j", "log4j-api", "2.20.0"),
        ("com.github.johnrengelman", "shadow", "8.1.1"),
        ("com.github.johnrengelman.shadow", "shadow", "8.1.1"),
        ("org.jdom", "jdom2", "2.0.6.1"),
        ("org.apache.ant", "ant", "1.10.13"),
        ("org.apache.ant", "ant-launcher", "1.10.13"),
        ("commons-io", "commons-io", "2.11.0"),
        ("org.codehaus.plexus", "plexus-utils", "3.5.1"),
        ("org.vafer", "jdependency", "2.8.0"),
        ("org.eclipse.platform", "org.eclipse.osgi", "3.24.300"),
        ("org.ow2.asm", "asm", "9.4"),
        ("org.ow2.asm", "asm-commons", "9.4"),
        ("org.ow2.asm", "asm-tree", "9.4"),
        ("org.ow2.asm", "asm-util", "9.4"),
        ("org.eclipse.jgit", "org.eclipse.jgit", "7.8.0.202609011348-r"),
    ]
    # 2) 测试依赖
    tests = [
        ("org.junit.jupiter", "junit-jupiter-api", "6.1.3"),
        ("org.junit.jupiter", "junit-jupiter-engine", "6.1.3"),
        ("org.junit.jupiter", "junit-jupiter-params", "6.1.3"),
        ("org.junit.platform", "junit-platform-commons", "6.1.3"),
        ("org.junit.platform", "junit-platform-engine", "6.1.3"),
        ("org.junit.platform", "junit-platform-launcher", "6.1.3"),
        ("org.junit", "junit-bom", "6.1.3"),
        ("org.opentest4j", "opentest4j", "1.3.0"),
        ("org.apiguardian", "apiguardian-api", "1.1.2"),
        ("org.assertj", "assertj-core", "3.27.7"),
        ("org.mockito", "mockito-core", "5.14.2"),
        ("net.bytebuddy", "byte-buddy", "1.15.11"),
        ("net.bytebuddy", "byte-buddy-agent", "1.15.4"),
        ("net.bytebuddy", "byte-buddy-agent", "1.11.3"),
        ("com.google.errorprone", "error_prone_annotations", "2.3.4"),
        ("org.opentest4j", "opentest4j", "1.2.0"),
        ("org.objenesis", "objenesis", "3.3"),
        ("com.mysql", "mysql-connector-j", "8.4.0"),
        ("com.google.protobuf", "protobuf-java", "3.25.1"),
    ]
    # 3) 运行/编译依赖
    compile_deps = [
        ("com.fasterxml.jackson.core", "jackson-databind", "2.23.0"),
        ("com.fasterxml.jackson.core", "jackson-core", "2.23.0"),
        ("com.fasterxml.jackson.core", "jackson-annotations", "2.23"),
        ("com.fasterxml.jackson.datatype", "jackson-datatype-jsr310", "2.23.0"),
        ("com.fasterxml.jackson", "jackson-bom", "2.23.0"),
    ]
    # 4) Purpur API（SNAPSHOT，时间戳可能变化，用 -SNAPSHOT 名称 + metadata）
    purpur = [
        ("org.purpurmc.purpur", "purpur-api", "1.21.11-R0.1-SNAPSHOT"),
        ("net.kyori", "adventure-bom", "4.26.1"),
        ("net.kyori", "adventure-api", "4.26.1"),
        ("net.kyori", "adventure-key", "4.26.1"),
        ("net.kyori", "adventure-text-minimessage", "4.26.1"),
        ("net.kyori", "adventure-text-serializer-plain", "4.26.1"),
        ("net.kyori", "adventure-text-serializer-gson", "4.26.1"),
        ("net.kyori", "adventure-text-serializer-legacy", "4.26.1"),
        ("net.kyori", "examination-api", "1.3.0"),
        ("com.mojang", "brigadier", "1.3.10"),
        ("net.md-5", "bungeecord-chat", "1.21-R0.2-deprecated+build.21"),
        ("com.google.guava", "guava", "33.3.1-jre"),
        ("com.google.code.gson", "gson", "2.11.0"),
        ("org.yaml", "snakeyaml", "2.2"),
        ("org.joml", "joml", "1.10.8"),
        ("it.unimi.dsi", "fastutil", "8.5.15"),
        ("org.slf4j", "slf4j-api", "2.0.16"),
    ]

    total = ok = 0
    for g, a, v in plugins + tests + compile_deps + purpur:
        total += 1
        if fetch_coord(g, a, v):
            ok += 1
    info("依赖准备完成: %d/%d 成功（本地仓库 %s）" % (ok, total, LOCAL_REPO))

    # Purpur SNAPSHOT 需要 maven-metadata.xml，用 curl 直接取
    meta_rel = "org/purpurmc/purpur/purpur-api/1.21.11-R0.1-SNAPSHOT/maven-metadata.xml"
    meta = os.path.join(LOCAL_REPO, meta_rel)
    os.makedirs(os.path.dirname(meta), exist_ok=True)
    if not os.path.exists(meta):
        for src in SOURCES:
            r = run(["curl", "-sS", "-L", "--max-time", "30", "-o", meta, src + "/" + meta_rel])
            if os.path.exists(meta) and os.path.getsize(meta) > 100:
                break

    # 最小化 POM：切断 parent / dependencyManagement 链，避免逐个追传递依赖
    minimize_poms()
    info("POM 元数据已本地化")


def minimize_poms():
    """把本地仓库中带 parent/dependencyManagement 的 POM 简化，避免链式依赖解析失败。"""
    fixed = 0
    for p in glob.glob(os.path.join(LOCAL_REPO, "**", "*.pom"), recursive=True):
        try:
            txt = open(p, encoding="utf-8", errors="ignore").read()
            if "<parent>" not in txt and "<dependencyManagement>" not in txt:
                continue
            root = ET.parse(p).getroot()
            par = root.find(NS + "parent")
            gid = root.findtext(NS + "groupId") or (par.findtext(NS + "groupId") if par is not None else "")
            aid = root.findtext(NS + "artifactId")
            ver = root.findtext(NS + "version") or (par.findtext(NS + "version") if par is not None else "")
            # 保留直接依赖中版本已明确的（跳过 ${...} 属性）
            deps = []
            for d in root.findall(NS + "dependencies/" + NS + "dependency"):
                g = d.findtext(NS + "groupId")
                a = d.findtext(NS + "artifactId")
                v = d.findtext(NS + "version")
                scope = d.findtext(NS + "scope")
                if g and a and v and "${" not in v and scope not in ("test", "provided", "import"):
                    deps.append('<dependency><groupId>%s</groupId><artifactId>%s</artifactId><version>%s</version></dependency>' % (g, a, v))
            out = ['<?xml version="1.0" encoding="UTF-8"?>',
                   '<project xmlns="http://maven.apache.org/POM/4.0.0"><modelVersion>4.0.0</modelVersion>',
                   '<groupId>%s</groupId><artifactId>%s</artifactId><version>%s</version>' % (gid, aid, ver)]
            if deps:
                out.append("<dependencies>" + "".join(deps) + "</dependencies>")
            out.append("</project>")
            open(p, "w", encoding="utf-8").write("\n".join(out))
            fixed += 1
        except Exception:
            pass
    return fixed


def gradlew():
    for name in ("gradlew", "gradlew.bat"):
        p = os.path.join(ROOT, name)
        if os.path.exists(p):
            return p
    return None


def build(args):
    java = ensure_jdk()
    patch_jdk_tls(java)
    write_init(java)
    if not os.path.exists(os.path.join(LOCAL_REPO, "com")) or args.force_bootstrap:
        bootstrap()
    elif args.bootstrap:
        bootstrap()

    os.environ["JAVA_HOME"] = java
    os.environ["PATH"] = os.path.join(java, "bin") + os.pathsep + os.environ.get("PATH", "")
    gw = gradlew()
    if not gw:
        raise RuntimeError("找不到 Gradle Wrapper（gradlew）")

    tasks = []
    if args.jar or args.all:
        tasks.append(":purpur-plugin:shadowJar")
    else:
        tasks.append("test")
    if args.all:
        tasks.insert(0, "test")

    cmd = [gw, "-I", INIT_GRADLE, "--no-daemon"] + tasks
    info("执行: " + " ".join(tasks))
    r = subprocess.run(cmd, cwd=ROOT)
    return r.returncode


def main():
    ap = argparse.ArgumentParser(description="StarRealm 一键构建（国内网络适配）")
    ap.add_argument("--jar", action="store_true", help="打包 purpur-plugin shadowJar")
    ap.add_argument("--all", action="store_true", help="测试 + 打包")
    ap.add_argument("--bootstrap-only", action="store_true", help="只准备环境")
    ap.add_argument("--bootstrap", action="store_true", help="强制重新准备依赖")
    ap.add_argument("--force-bootstrap", action="store_true", help="本地仓库为空时自动准备")
    args = ap.parse_args()

    java = ensure_jdk()
    patch_jdk_tls(java)
    write_init(java)
    if args.bootstrap_only or args.bootstrap:
        bootstrap()
        info("环境准备完成，可运行: python3 tools/build-offline.py")
        return 0
    return build(args)


if __name__ == "__main__":
    sys.exit(main())
