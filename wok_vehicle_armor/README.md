# WOK步战附属-载具部位血量 1.3.3

沿用游戏显示名 WOK Vehicle Armor、模组 ID `wok_vehicle_armor` 和 MIT 许可。此目录替换旧工程 `wok_vehicle_health`，旧版可从提交 `f27a1d7` 找回。

## 构建

在仓库根目录使用 JDK 17 和仓库自带的 Gradle 8.8 Wrapper。

```powershell
.\gradlew.bat -p wok_vehicle_armor clean build
```

默认读取 `E:\MC针剂` 下的 libraries 和 `versions\1.20.1-Forge_47.4.22` 实例。换盘可传 `-PminecraftHome=F:/Minecraft`，实例位置不同可另传 `-PinstanceDir=F:/Minecraft/versions/MyForge`。需要已安装并完成初始化的 Forge 客户端、合并版版本 JSON、Superb Warfare 0.8.9.2、TaCZ 1.2.0 和 Kotlin for Forge（本次为 4.12.0）。首次运行 Wrapper 可能需要下载 Gradle，缓存齐全后可加 `--offline`。

源码已使用正式环境 SRG 名称，直接以 Forge 补丁类和本地运行库编译。依赖不会打入成品。构建会运行原作者的断言和离线 Mixin 检查，测试生成的数据仅放在 build 下。

成品为 `build/libs/wok-vehicle-armor-1.3.3-mc1.20.1.jar`。构建不会自动安装。部署前备份存档和旧包，客户端与服务端使用相同版本，移出旧载具模块、同 ID 旧包及冲突的 `civilized_sbw`。旧工程配置和存档没有经过迁移验证。

## 来源与验收

原包的 29 份生产 Java 文件和 10 份测试 Java 文件均原样保留。102 份 data 资源和 LICENSE 从同版成品恢复。新增构建脚本和测试服务注册文件。

- src.zip SHA-256 为 `7c1918e5604588d80d369ff4be420558b6c71a2d84d6a49e496f20a9f7fe8cd8`。
- 原版 JAR SHA-256 为 `de0d8a368d43336e0b90b1b33e9993ab53297b7328cd03352586b73ff8389c2e`。
- JDK 17.0.19 重编译后，资源逐字节一致。清单和三个类的编译输出与原包有差异，未要求整包哈希相同。
- 2026-12-03 在正式版副本进入单人载具测试场，四个网络通道双向握手成功，正常保存退出。尚未逐项实测玩法或独立专用服务器。
