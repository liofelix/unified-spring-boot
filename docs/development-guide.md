# Java / Spring Boot 开发规范

本规范适用于本仓库的 Java、Spring Boot 和 Maven 变更。「必须」用于代码评审验收，「建议」用于通常适用的做法，可按场景调整。Java 编码规则参考阿里巴巴 Java 开发手册，框架用法参考 Spring 官方文档。

## Java 编码

- **必须** 使用 UTF-8、4 个空格缩进和显式导入。类、方法及控制语句的左花括号与声明同行，`if`、`for` 和 `while` 即使只有一条语句也使用花括号。
- **必须** 使用英文语义命名。包名全小写，类型用 `UpperCamelCase`，方法、参数和局部变量用 `lowerCamelCase`，常量用 `UPPER_SNAKE_CASE`。给有业务含义的固定值命名，例如 `MAX_PAGE_SIZE`。
- **必须** 为集合及其他泛型类型声明类型参数。返回集合的方法在无结果时返回空集合。可缺省的单值在接口契约中明确其含义，并在使用前处理缺省情况。
- **必须** 避免吞掉异常。能恢复时在当前层处理，需要上层决策时抛出有意义的异常。包装异常时保留原始异常作为 `cause`，避免同一故障在多层重复记录。
- **建议** 用注释说明业务约束、兼容原因和边界条件。公开方法存在非显而易见的输入约束、返回约定或异常行为时，用 Javadoc 说明。

## Spring Boot 与 Maven

- **必须** 以 [pom.xml](../pom.xml) 中的 `java.version` 和 Spring Boot 父 POM 为兼容基线。当前 Java 目标版本为 17。Spring Boot 已管理的依赖沿用其版本，确需覆盖时在评审中说明原因及兼容性验证结果。
- **必须** 在应用启动类所在包或其子包下组织 Spring 组件。按业务需要划分职责，Controller 处理 HTTP 入参和响应，Service 承载业务规则，数据访问组件处理持久化。应用组件的必需依赖通过构造器注入。
- **必须** 在 [application.yaml](../src/main/resources/application.yaml) 中提供可提交的默认配置，部署差异通过 Profile、环境变量或外部配置注入。密码、令牌和私钥通过部署环境的密钥渠道提供。建议用 `@ConfigurationProperties` 绑定成组配置，按需校验必填项和取值范围。
- **必须** 在引入持久层后，于 Service 的业务操作边界管理事务。需要原子性的多步写入放在同一事务中。使用 `@Transactional` 时确认调用经过 Spring 代理，按业务要求设置回滚条件并验证失败后的数据状态。

## 数据库发布

版本化 SQL 由数据库发布流程审核并执行，发布记录保存在变更单或流水线中。新空库先执行 [001 建表与角色初始化脚本](../db/releases/001_create_users_and_roles.sql)，再部署应用。已有业务表的库核对结构和系统角色后登记基线，从后续增量脚本继续发布。

本地空库可从仓库根目录执行以下命令。将 `$RELEASE_TEST_DB` 指向用于发布验证的 PostgreSQL 空库。

```bash
psql -X -v ON_ERROR_STOP=1 --single-transaction \
  --dbname="$RELEASE_TEST_DB" --file=db/releases/001_create_users_and_roles.sql
```

使用 `SPRING_DATASOURCE_URL`、`SPRING_DATASOURCE_USERNAME` 和 `SPRING_DATASOURCE_PASSWORD` 指定已发布的数据库。应用启动时关闭 SQL 脚本初始化，并由 Hibernate `ddl-auto: validate` 校验结构。运行完整测试同样需要已执行发布 SQL 的测试库。

## HTTP 接口与日志

- **必须** 在 HTTP 边界校验调用方输入。启用 Jakarta Bean Validation 的接口，在请求对象上声明约束，并按 Spring MVC 的参数校验方式触发校验。依赖业务状态的校验放在业务层。
- **必须** 让 HTTP 状态码反映处理结果。参数无效使用 `400`，资源不存在使用 `404`，与当前资源状态冲突使用 `409`。多处共有的异常映射使用 `@RestControllerAdvice`，意外故障返回通用错误信息，堆栈留在服务端日志中。
- **必须** 修改已有接口前核对路径、HTTP 方法、状态码、响应字段和字段含义。若需求涉及破坏性变更，在评审中写明受影响的调用方和迁移方式。当前 `GET /api` 返回 `200` 和 JSON `{"name":"Unified Spring Boot"}`，契约断言见 [ApplicationInfoControllerTest](../src/test/java/com/unified/unifiedspringboot/web/controller/ApplicationInfoControllerTest.java)。
- **必须** 使用应用日志框架记录故障，日志中移除或脱敏密码、令牌和个人敏感信息。建议使用 SLF4J 参数化日志，并在可用时记录请求或业务标识以便排查。

## 测试与本地验证

- **建议** 用 JUnit 单元测试验证独立业务规则，用 `@WebMvcTest` 和 MockMvc 验证路由、序列化、状态码及错误响应，用 `@SpringBootTest` 验证应用装配和需要完整上下文的集成场景。
- **必须** 针对变更验证正常路径和相关的边界或失败路径。接口变更按影响断言状态码、媒体类型和关键字段。测试数据应独立于生产数据和其他测试的执行顺序。
- 从仓库根目录执行 [Maven Wrapper 命令](../AGENTS.md#常用命令)。Maven 通过 [.mvn/maven.config](../.mvn/maven.config) 加载 [.mvn/settings.xml](../.mvn/settings.xml)。

## 评审清单

- [ ] 命名、类型和异常处理符合 Java 约定，代码兼容 POM 声明的 Java 目标版本。
- [ ] 应用组件职责清晰，配置默认值适合提交，敏感信息通过部署环境管理。
- [ ] 接口输入已校验，状态码和响应符合约定。影响现有调用方时已说明迁移方式。
- [ ] 相关测试覆盖正常、边界和失败路径。涉及依赖、打包或应用装配时已记录 `verify` 的结果或阻塞原因。

## 项目 Java 命名与包组织

- **必须** 包名全部使用小写、单数的英文名。当前业务包为 `authentication`、`identity` 和 `web`。
- **必须** 类、接口、枚举和记录类型使用 `UpperCamelCase`。普通技术缩写按单词首字母大写书写，例如 `Api`、`Jwt`、`Http`、`Json` 和 `Uuid`。领域模型缩写 `DTO`、`VO`、`BO`、`DO` 保留大写。
- **必须** 方法、参数和字段使用 `lowerCamelCase`。变量名应表达业务含义，避免 `req`、`res`、`repo` 等缩写。布尔字段使用 `enabled`、`deleted` 等状态名，访问器可使用 `isEnabled()`。
- **必须** 常量和枚举值使用 `UPPER_SNAKE_CASE`。
- **必须** 测试类以被测类型或场景名开头并以单数 `Test` 结尾。测试方法使用 `should` 开头，并说明预期行为和触发场景。
- **必须** Java 源文件名与顶层类型名称一致。配置类使用 `Configuration` 后缀，配置属性类使用 `Properties` 后缀，HTTP 请求和响应类型分别使用 `Request` 与 `Response` 后缀。
- **必须** 按业务模块组织代码，在模块内部使用职责子包，例如 `controller`、`service`、`repository`、`entity`、`request`、`response`、`configuration`、`converter` 和 `handler`。没有对应实现时不创建空包。
- **建议** Spring Data 数据访问接口使用 `Repository` 后缀。Service 是否拆分接口与实现类按业务和调用边界确定，新增实现类使用 `Impl` 后缀。
- **必须** 重命名 Java 包、类或字段时核对 HTTP 路径、JSON 字段、配置键、数据库表及列名、Redis 键等外部标识，避免 Java 内部重命名改变已发布契约。

## 参考资料

- [阿里巴巴 Java 开发手册（P3C）](https://github.com/alibaba/p3c)
- [Spring Boot 参考文档](https://docs.spring.io/spring-boot/reference/)
- [Spring Framework Web MVC 参考文档](https://docs.spring.io/spring-framework/reference/web/webmvc.html)
