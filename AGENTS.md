# 仓库协作指南

- 从仓库根目录使用 Maven Wrapper。Java 目标版本和 Spring Boot 版本以 [pom.xml](pom.xml) 为准，Maven 镜像配置由 [.mvn/maven.config](.mvn/maven.config) 加载。
- 修改 Java 代码、Spring 配置、HTTP 接口或测试前，阅读 [Java / Spring Boot 开发规范](docs/development-guide.md) 的对应章节。
- 应用入口所在包为 `com.unified.unifiedspringboot`。新增 Spring 组件放在该包或其子包下，测试按 `src/main/java` 的包结构放到 `src/test/java`。

## 常用命令

| 用途 | macOS / Linux | Windows |
| --- | --- | --- |
| 本地启动 | `./mvnw spring-boot:run` | `.\mvnw.cmd spring-boot:run` |
| 执行测试 | `./mvnw test` | `.\mvnw.cmd test` |
| 验证构建 | `./mvnw verify` | `.\mvnw.cmd verify` |

## 变更与验证

- 编辑前用 `git status --short` 核对工作区，保留已有改动，将差异限定在当前任务范围内。
- 修改 Java 代码、配置或接口时运行相关测试。涉及依赖、打包或应用装配时运行 `./mvnw verify`。文档改动检查相对链接、命令和示例。
- 交付时说明实际执行的验证及结果。构建受 JDK、网络或依赖解析阻塞时，记录具体失败原因。
