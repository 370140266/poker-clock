# Windows 安装包构建说明

本目录把 PokerClock 打包成面向最终用户的 Windows 安装程序，目标电脑**不需要安装 Java**。

产物：

| 文件 | 用途 |
|---|---|
| `dist/PokerClock-Setup-1.0.0.exe` | 安装程序：桌面/开始菜单快捷方式、卸载项、可选开机自启 |
| `dist/PokerClock-Portable-1.0.0.zip` | 绿色便携版：解压后双击 `PokerClock.exe`，数据保存在程序目录 |
| `dist/SHA256SUMS.txt` | 校验和 |

## 为什么采用这个方案

参考的 SmartSentinel 实际上是一个**绿色包**：自带 `env/jre`、`nginx`、主程序和 `start.bat`，没有真正的安装程序。PokerClock 沿用其核心思路（自带 JRE），并补齐桌面软件应有的体验：

```
PokerClock.exe              原生启动器（C# / .NET Framework 4，系统自带）
runtime/                    Temurin JRE 8（构建时下载，随包分发）
app/pokerclock.jar          Spring Boot 可执行 jar
config/pokerclock.env       端口、管理员口令、JVM 参数
README.txt                  最终用户说明
```

启动器使用 `javaw.exe` 在后台启动 Spring Boot，轮询 `GET /api/public/health`，成功后再打开浏览器；之后常驻托盘，可打开管理界面/大屏、数据目录、日志，启停服务，切换开机自启。

安装程序用 **NSIS 3.10** 生成（构建时自动下载便携版，无需安装 NSIS）。安装为**当前用户**范围，默认目录 `D:\poker-clock`（安装向导中可修改），不触发 UAC；用户数据放在 `%LOCALAPPDATA%\PokerClock`，卸载时保留。

默认安装目录可在构建时覆盖：

```bash
packaging/build-installer.sh --install-dir=D:\poker-clock
POKERCLOCK_INSTALL_DIR=D:\poker-clock packaging/build-installer.sh
```

要求路径为绝对 Windows 路径。写入自定义盘符目录时，当前用户需对该目录有创建/写入权限；安装程序会以当前用户身份运行，不会自动提权。

## 构建

在 Windows + Git Bash 环境执行：

```bash
packaging/build-installer.sh
```

脚本会：

1. `mvn -DskipTests package` 生成 `pokerclock-web/target/pokerclock.jar`
2. 首次构建时下载并缓存 Temurin JRE 8 与 NSIS 到 `packaging/cache/`
3. 生成应用图标（`assets/make-icon.ps1`）
4. 用系统自带的 `csc.exe` 编译 `launcher/PokerClockLauncher.cs`
5. 组装 `packaging/build/PokerClock/`
6. 调用 `makensis` 生成安装程序，并生成便携版 zip 与 SHA256

只改前端/Java 代码、已有 jar 时：

```bash
mvn -DskipTests package
packaging/build-installer.sh --skip-build
```

依赖：JDK 8、Maven、Git Bash、Windows 自带的 .NET Framework 4（`csc.exe`）、首次构建可访问 GitHub（Temurin）与 SourceForge（NSIS）。

## 运行配置

安装目录下 `config/pokerclock.env`：

```ini
SERVER_PORT=8080
# POKERCLOCK_ADMIN_PASSWORD=poker123
# POKERCLOCK_DB_PATH=
JAVA_OPTS=-Xms256m -Xmx1024m -Dfile.encoding=UTF-8 -Dsun.jnu.encoding=UTF-8
OPEN_BROWSER=true
```

- 修改后需从托盘退出再启动。
- 安装版默认数据库：`%LOCALAPPDATA%\PokerClock\data\pokerclock.db`。
- 便携版检测到程序目录下的 `portable.flag` 后，数据写在程序目录的 `data/`。
- 也可用 `POKERCLOCK_HOME` 环境变量指定数据根目录（命令行启动时）。
- 日志在数据根目录的 `logs/pokerclock.log`，单文件超过 5 MB 会自动轮转一份 `.1`。

## 安装/卸载行为

- 安装程序先结束正在运行的 `PokerClock.exe`（含其 Java 子进程），再覆盖文件，便于升级。
- 桌面快捷方式、开始菜单项、卸载注册表项均按当前用户创建。
- 可选“开机自动启动”组件，写入 `HKCU\...\Run`，以 `--silent` 启动（不自动打开浏览器）。
- 卸载会删除安装目录和快捷方式，但**保留用户数据** `%LOCALAPPDATA%\PokerClock`。
- 安装包为 64 位；32 位 Windows 会在启动安装时提示不支持。

## 代码签名

当前产物未签名，Windows SmartScreen 可能提示“未知发布者”。正式分发建议购买代码签名证书，然后：

```powershell
signtool sign /fd SHA256 /tr http://timestamp.digicert.com /td SHA256 /a dist\PokerClock-Setup-1.0.0.exe
signtool sign /fd SHA256 /tr http://timestamp.digicert.com /td SHA256 /a packaging\build\PokerClock\PokerClock.exe
```

需在编译安装程序前先签启动器，再签安装包。

## 其他可选方案

| 方案 | 优点 | 代价 / 适用性 |
|---|---|---|
| **本方案：JRE 8 + 原生启动器 + NSIS** | 保持 JDK 8 运行时完全一致；托盘/浏览器体验好；安装包小（约 58 MB）；不依赖额外商业工具 | 启动器需少量 C# 维护；无自动更新 |
| `jpackage`（JDK 14+） | JDK 官方工具，可生成 app-image / msi / exe；自带运行时 | 需 JDK 17+ 与 WiX；运行时变成 Java 17，需回归测试；对 Spring Boot fat jar 需要指定 `JarLauncher`；`.exe` 安装器仍依赖 WiX |
| Launch4j + Inno Setup | 成熟组合，Launch4j 负责 exe，Inno 负责安装器 | 多一个第三方包装层；托盘/浏览器逻辑仍需另写；Inno 需安装 |
| install4j / exe4j | 商业级安装器，自动更新、JRE 下载、服务安装 | 商业授权；对开源/内部工具偏重 |
| WinSW / NSSM + zip | 可作为 Windows 服务常驻，适合无人值守服务器 | 没有安装向导和桌面快捷方式；交互体验弱 |
| GraalVM native-image | 单 exe、启动快、体积小 | Spring Boot 2.6 + MyBatis + 反射配置复杂，构建时间长，当前项目收益低 |
| Electron/Tauri 套壳 | 可做桌面窗口 | 应用本身已是本地 Web，套壳只增加体积与维护成本 |

如果后续升级到 Spring Boot 3 / Java 17，推荐改用 `jpackage` 直接生成安装包；当前选择 JRE 8 + NSIS 是为了严格保持用户指定的 JDK 1.8 运行环境。

## 已验证

- 静默安装到自定义目录、桌面/开始菜单快捷方式、卸载注册表项。
- 安装后启动，4–5 秒内健康检查通过，首页与 API 正常。
- 自定义端口 `8091` 与管理员口令生效，旧口令返回 401。
- 第二次启动不会产生第二个服务进程。
- 便携模式数据写入程序目录。
- 静默卸载后安装目录、快捷方式、注册表项清理干净，`%LOCALAPPDATA%\PokerClock` 数据保留。
