# TCA 开发规范

本项目沿用 [Food Industrial](https://github.com/Tonywww2/Food-Industrial) 的 Stonecutter 单源码树和分层检查。仅维护有对应官方 TacZ 的两个节点。

| 节点 | Java | 构建 |
| --- | --- | --- |
| 1.20.1-forge | 17 | Architectury Loom |
| 1.21.1-neoforge | 21 | ModStitch + ModDevGradle |

- Gradle 9.5 使用 JDK 25 启动守护进程。提交源码保持 Forge 激活态。版本号、加载器、元数据和依赖坐标在各节点 gradle.properties 中维护。
- 加载器引用、Stonecutter 条件和签名有差异的 API 只放在 platform。按模块提供语义方法，版本差异使用版本谓词，加载器差异使用加载器常量。两个节点均使用 ResourceLocation，保持对 TacZ 公共接口的兼容。
- 共享资源放在 src/main/resources。每个节点从自己的 versions/<节点>/src/generated/resources 读取生成资源。修改生成器后运行两个节点的 runData，检查有意之外的资源差异。
- 目录与依赖关系见 [ARCHITECTURE.md](ARCHITECTURE.md)。新增模块同时维护层次表、入口和 package-info.java。跨模组的可选类型通过兼容模块隔离。
- 合入前在两个节点运行 build 和 test。修改事件、Mixin 或渲染时还需要分别检查 runServer、runClient 和登录后 /reload。不要用构建成功替代游戏内验证。

```powershell
.\gradlew.bat :1.20.1-forge:build :1.21.1-neoforge:build
.\gradlew.bat :1.20.1-forge:runData :1.21.1-neoforge:runData
```

## 依赖与开发环境

- 在各节点声明 `deps.mod.*`。构建时从官方 TaCZ 文件中解析同版 Lua 库，Forge 开发环境另外提取并重映射模型依赖。发布包不内嵌 TaCZ。
- Forge 的 `deps.dev.*` 只在游戏运行任务中加入。`-PtcaWithout=all` 只加载必要依赖。`-PtcaWith=arcana` 开启可选联动，也支持原有的 `-PwithArcana=true`。
- `platform` 内的分支使用 `//? if forge {` 等 Stonecutter 标记，保持默认节点可直接编译。模组 ID 与日志统一取自 `core.ModInfo`。
- 新增内容模块时在 `content.Content` 登记，依赖保持向下。可选联动只在前置满足时加载。大类按职责拆分，配方构造与 CSV 读取分别维护。
