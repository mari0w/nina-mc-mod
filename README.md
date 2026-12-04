# Nina

Minecraft **Java 版**个人模组，使用 Fabric。

## 使用

游戏使用 Fabric Loader 0.20.1 或以上。把与游戏版本对应的 Nina 和 Fabric API 放进 `mods`。升级时用新版 JAR 替换旧版。单人游戏装在客户端即可。联机时，客户端和服务器都要安装。

| 功能 | 键盘默认键 | 手柄默认键 |
| --- | --- | --- |
| 一键整理 | 打开箱子后按 `R` | `LB + Y`，PlayStation 手柄为 `L1 + △` |
| 连锁采集 | 按住数字 `1` 左边的波浪线键，再正常挖掘或砍伐 | 按住 `LB`（`L1`），再用已绑定的挖掘键 |

整理只处理箱式菜单内的容器格，包括单箱、双箱、陷阱箱、末影箱和木桶。相同物品且属性一致时会合并堆叠，再按物品 ID 排序。鼠标拿着物品时，先放回物品再按整理键。

连锁只在生存模式生效。用斧头砍原木，或用能正常掉落矿物的镐挖矿。只会连锁到六个方向上接触、与第一格属于同种方块的方块。每次最多 32 格，包含第一格。工具用完或换掉时停止，掉落、经验、耐久按原版处理。

手柄快捷键读取游戏输入库识别的标准手柄。26.3 使用 SDL3，其他构建目标使用 GLFW。需要用手柄打开箱子、挖掘或移动时，继续用已有的手柄控制模组或 Steam Input 绑定这些原版操作。

## 小地图

右上角默认显示朝北的地形小地图，覆盖玩家周围 128 × 128 格，并显示当前的 X、Y、Z 方块坐标。青色代表好友，金色代表其他玩家，红色代表怪物，绿色代表动物。只显示客户端已加载的区域和实体，实体的高度差范围为上下各 24 格。主世界和末地显示地表，下界显示当前高度附近的地面。

同队玩家自动标为好友。26.2、26.3 也识别原版好友。其他好友可在「Nina配置」的「小地图好友」填入玩家名，用逗号分隔。可以在同一页关闭小地图。

## 配置

在原版「选项」底部打开「Nina配置」。点击键盘按键的按钮后，按下要绑定的键。手柄组合键和连锁数量可直接编辑。点「完成」保存并生效，点「取消」放弃本次修改，也可以恢复默认值。

首次加载时写入 `config/nina-mc-mod.properties`。快捷键和本机主持世界的连锁上限通过界面即时生效。独立服务器使用自己的配置文件，手动编辑后重启服务器。

```properties
chainLimit=32
sortKey=key.keyboard.r
chainKey=key.keyboard.grave.accent
sortGamepad=LEFT_BUMPER+Y
chainGamepad=LEFT_BUMPER
minimapEnabled=true
minimapFriends=
```

- `chainLimit` 范围为 1–128。设为 1 时，每次只处理手动破坏的那一格。
- 键盘可改为 `key.keyboard.f`、`key.keyboard.left.alt` 等 Minecraft 键名。
- 手柄可用 `A`、`B`、`X`、`Y`、`LEFT_BUMPER`、`RIGHT_BUMPER`、`BACK`、`START`、`GUIDE`、`LEFT_THUMB`、`RIGHT_THUMB` 和 `DPAD_UP`、`DPAD_DOWN`、`DPAD_LEFT`、`DPAD_RIGHT`。用 `+` 连接组合键，用 `NONE` 关闭对应的手柄快捷键。

## 构建与测试

使用 JDK 25 构建。当前构建目标为 `1.21.8`、`1.21.9`、`1.21.10`、`1.21.11`、`26.1`、`26.1.1`、`26.1.2`、`26.2`、`26.3`。每个版本单独打包，每个 JAR 的 Minecraft 版本要求为精确匹配。1.21.x 游戏运行时使用 Java 21 或以上，26.x 使用 Java 25 或以上。

```sh
./gradlew build
./gradlew build -PmcVersion=26.3
```

产物在 `build/<Minecraft版本>/libs/`。单元测试覆盖整理、连锁上限、配置、输入状态和小地图坐标换算。JaCoCo 检查核心模块的行覆盖率、分支覆盖率均达到 80%，报告在 `core/build/reports/jacoco/test/`。构建和单元测试无需启动游戏。
