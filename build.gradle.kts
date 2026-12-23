import com.diffplug.gradle.spotless.SpotlessExtension
import io.spring.gradle.dependencymanagement.dsl.DependencyManagementExtension
import org.gradle.api.tasks.bundling.Jar
import org.gradle.api.tasks.javadoc.Javadoc
import org.gradle.external.javadoc.StandardJavadocDocletOptions
import org.springframework.boot.gradle.plugin.SpringBootPlugin
import org.springframework.boot.gradle.tasks.run.BootRun

// 独立任务调度中心工程：GPL-3.0 边界独立部署，零依赖 panova-boot 任何模块
plugins {
    java
    idea
    checkstyle
    alias(libs.plugins.spring.boot)
    alias(libs.plugins.spring.dependency.management)
    alias(libs.plugins.spotless)
    alias(libs.plugins.versions)
}

group = "cn.zclabs.panova"
version = "1.0.0-alpha.1"

// 依赖更新检查忽略预发布版本，避免建议升级到 alpha/beta/rc 等不稳定版本
tasks.withType<com.github.benmanes.gradle.versions.updates.DependencyUpdatesTask> {
    rejectVersionIf {
        listOf("alpha", "beta", "rc", "cr", "m", "preview")
            .any { candidate.version.lowercase().contains(it) }
    }
}

repositories {
    // mavenCentral 优先，保证构建可复现；mavenLocal 仅作本地调试快照的回退来源
    mavenCentral()
    mavenLocal()
}

val commonsCodecVersion = libs.versions.commons.codec.get()

// 导入 Spring Boot BOM，统一约束传递依赖版本并覆盖已知 CVE 版本
extensions.configure<DependencyManagementExtension> {
    imports {
        mavenBom(SpringBootPlugin.BOM_COORDINATES)
    }
    dependencies {
        // 覆盖 Spring Boot BOM 的 1.22.1，修复 CVE-2026-119078
        dependency("commons-codec:commons-codec:$commonsCodecVersion")
    }
}

// Toolchain：libs.versions.toml → java
java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(libs.versions.java.get().toInt())
    }
}

dependencies {
    implementation(libs.spring.boot.starter.webmvc)
    implementation(libs.spring.boot.starter.restclient)
    implementation(libs.spring.boot.starter.validation)
    implementation(libs.spring.boot.starter.flyway)
    implementation(libs.spring.boot.starter.actuator)
    implementation(libs.flyway.database.postgresql)
    implementation(libs.postgresql)
    implementation(libs.mybatis.plus.spring.boot4.starter)
    implementation(libs.mybatis.plus.jsqlparser)
    implementation(libs.xxl.job.core)
    implementation(libs.guava)
    implementation(libs.commons.lang3)
    implementation(libs.mapstruct)

    // Lombok 注解编译期可见；处理器只放在注解处理路径，不进入编译类路径
    compileOnly(libs.lombok)
    annotationProcessor(libs.lombok)
    annotationProcessor(libs.mapstruct.processor)
    annotationProcessor(libs.lombok.mapstruct.binding)
    annotationProcessor(libs.spring.boot.configuration.processor)

    testImplementation(libs.spring.boot.starter.test)
    testImplementation(libs.h2)
    testImplementation(libs.archunit.junit5)
    testRuntimeOnly(libs.junit.platform.launcher)
}

// 把 MapStruct / Lombok 生成的代码目录标成源码根，IDE 里少报红
idea {
    module {
        generatedSourceDirs.add(file("build/generated/sources/annotationProcessor/java/main"))
    }
}

// 打包上游 xxl-job-admin 许可证与声明文件，满足 GPL-3.0 合规随包分发要求
tasks.processResources {
    from("third-party/xxl-job-admin") {
        into("META-INF/licenses/xxl-job-admin")
    }
}

// 本地 ./gradlew bootRun 固定以当前仓库根目录为工作目录，确保 .env 与日志目录路径稳定
tasks.named<BootRun>("bootRun") {
    workingDir = rootProject.projectDir
}

// 禁用普通 plain.jar，使 build/libs/ 下仅产出可直接运行及构建容器镜像的 executable bootJar
tasks.named<Jar>("jar") {
    enabled = false
}

// 保留方法参数名，使 @PathVariable / @RequestParam 可省略 value，并开启严格编译告警
tasks.withType<JavaCompile>().configureEach {
    options.compilerArgs.addAll(
        listOf("-parameters", "-Xlint:deprecation", "-Xlint:unchecked", "-Xlint:rawtypes")
    )
}

// Lombok 生成的构造器与访问器不在源码文档树中，忽略缺失项提示，保留引用和语法校验
tasks.withType<Javadoc>().configureEach {
    (options as StandardJavadocDocletOptions).addBooleanOption("Xdoclint:all,-missing", true)
    onlyIf("模块包含可生成文档的类型") {
        source.files.any { it.name != "package-info.java" }
    }
}

// Spotless 基础卫生检查：Java 代码格式化主导权交给 IntelliJ，CI 与本地校验只处理 import、换行、空白与 tab
extensions.configure<SpotlessExtension> {
    java {
        target("src/**/*.java")
        targetExclude("src/main/generated/**/*.java")
        leadingTabsToSpaces(4)
        removeUnusedImports()
        trimTrailingWhitespace()
        endWithNewline()
    }
}

// Checkstyle 代码规范检查，生成 XML 与 HTML 报告
extensions.configure<CheckstyleExtension> {
    toolVersion = libs.versions.checkstyle.get()
    configFile = rootProject.file("gradle/checkstyle/checkstyle.xml")
    isShowViolations = true
}

tasks.withType<Checkstyle>().configureEach {
    reports {
        xml.required.set(true)
        html.required.set(true)
    }
}

tasks.withType<Test>().configureEach {
    // 兜底把日志目录指向构建产物目录，防止加载 logback-spring.xml 时污染仓库目录
    systemProperty("panova.log.path", layout.buildDirectory.dir("test-logs").get().asFile.absolutePath)
    useJUnitPlatform()
}

tasks.named("check") {
    dependsOn("javadoc", "spotlessCheck")
}
