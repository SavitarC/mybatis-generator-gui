# mybatis-generator-gui (Fork)

本仓库 fork 自 [zouzg/mybatis-generator-gui](https://github.com/zouzg/mybatis-generator-gui)。

当前分支与上游 `master` 的共同基线为 [`dde1377`](https://github.com/zouzg/mybatis-generator-gui/commit/dde137711ac11e0a0ebc95be1d07a850b1365bf9)。以下仅记录本仓库相对该基线新增或修改的功能。

## 相比上游的新增与改动

### MySQL批量插入与更新

- 新增“批量插入/更新”生成选项，仅支持MySQL和MySQL 8。
- 为Mapper生成`batchInsert(List<T> list)`和`batchUpdate(List<T> list)`方法及对应XML。
- `batchInsert`使用多值`INSERT`，自动排除identity和generated-always列，并支持JDBC GeneratedKey回填。
- `batchUpdate`采用`CASE WHEN`实现Selective更新，值为`null`的字段不更新，无需开启`allowMultiQueries`。
- `batchUpdate`支持单主键和复合主键；没有主键或没有可更新字段时不生成该方法。
- 空列表、`null`列表或整批没有有效更新内容时生成无副作用SQL，避免无效或危险操作。

### 自动识别生成主键

- “主键(选填)”未填写时，通过JDBC元数据检测主键。
- 仅当表存在一个identity/auto-increment主键时，自动启用JDBC GeneratedKey。
- 自动配置会作用于`insert`、`insertSelective`和`batchInsert`，生成`useGeneratedKeys`、`keyProperty`和`keyColumn`。
- 复合主键和非自增主键不会自动启用；手动填写的主键配置始终优先。

### macOS与Apple Silicon兼容性

- SQLite JDBC由`3.8.11.2`升级到`3.42.0.0`，补充macOS ARM64原生库支持。
- 修复Apple Silicon原生应用启动时SQLite驱动无法加载的问题。
- 应用版本由`0.8.9-SNAPSHOT`更新为`0.9.0`。

### 原生安装包自动构建

- 新增GitHub Actions工作流，并行构建macOS ARM64、Windows x64和Linux x64原生安装包。
- Pull Request、`master`分支推送、`v*`版本标签和手动运行均会触发构建。
- 构建结果分别以DMG、EXE/MSI、DEB/RPM形式上传为Workflow Artifacts。
- 推送与`pom.xml`版本一致的`v*`标签时，会汇总安装包、生成SHA-256校验文件并自动发布GitHub Release。
- macOS构建会重新进行ad-hoc签名并校验DMG，避免旧版JavaFX Packager生成残缺签名。
- Maven会根据构建系统自动选择ICNS、ICO或PNG图标。

### 配置与日志存储

- 配置数据库由工作目录下的`./config/sqlite3.db`迁移到`~/.mybatis-generator-gui/sqlite3.db`。
- 日志迁移到`~/.mybatis-generator-gui/logs`。
- 首次启动时，如果新目录中没有配置数据库，会自动迁移旧版`./config/sqlite3.db`。
- 可通过JVM参数`-Dmybatis.generator.configDirectory=<目录>`覆盖默认配置目录。
