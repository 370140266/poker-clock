#!/usr/bin/env bash
#
# 构建 PokerClock Windows 安装包（自带 Temurin JRE 8，无需目标电脑安装 Java）
#
# 用法：
#   packaging/build-installer.sh                # 重新打包 jar 并生成安装包
#   packaging/build-installer.sh --skip-build   # 使用已有 pokerclock-web/target/pokerclock.jar
#   packaging/build-installer.sh --install-dir=D:\poker-clock
#   POKERCLOCK_INSTALL_DIR=D:\poker-clock packaging/build-installer.sh
#
# 安装目录默认 D:\poker-clock，可在构建时通过参数或环境变量覆盖。
#
set -euo pipefail

PKG_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
ROOT_DIR="$(cd "$PKG_DIR/.." && pwd)"
BUILD_DIR="$PKG_DIR/build"
CACHE_DIR="$PKG_DIR/cache"
DIST_DIR="$ROOT_DIR/dist"
APP_JAR="$ROOT_DIR/pokerclock-web/target/pokerclock.jar"
VERSION="1.0.0"
NSIS_VERSION="3.10"
INSTALL_DIR="${POKERCLOCK_INSTALL_DIR:-D:\\poker-clock}"

SKIP_BUILD=0
for arg in "$@"; do
  case "$arg" in
    --skip-build) SKIP_BUILD=1 ;;
    --install-dir=*) INSTALL_DIR="${arg#*=}" ;;
    -h|--help)
      sed -n '2,19p' "$0"
      exit 0
      ;;
    *)
      echo "未知参数: $arg" >&2
      exit 2
      ;;
  esac
done

# 去掉末尾斜杠，要求绝对 Windows 路径
while [[ "$INSTALL_DIR" == *\\ || "$INSTALL_DIR" == */ ]]; do
  INSTALL_DIR="${INSTALL_DIR%?}"
done
if [[ -z "$INSTALL_DIR" || ! "$INSTALL_DIR" =~ ^([A-Za-z]:[\\/]|\\\\) ]]; then
  echo "安装目录必须是绝对 Windows 路径，例如 D:\\poker-clock" >&2
  exit 2
fi

if [[ "$SKIP_BUILD" -eq 0 ]]; then
  echo "==> 构建 Spring Boot 可执行 jar"
  (cd "$ROOT_DIR" && mvn -q -DskipTests package)
fi

if [[ ! -f "$APP_JAR" ]]; then
  echo "找不到 $APP_JAR，请先执行 mvn package。" >&2
  exit 1
fi

mkdir -p "$BUILD_DIR" "$CACHE_DIR" "$DIST_DIR"

if [[ ! -f "$CACHE_DIR/temurin8-jre.zip" ]]; then
  echo "==> 下载 Temurin JRE 8"
  curl -L --fail --retry 3 --max-time 300 \
    -o "$CACHE_DIR/temurin8-jre.zip" \
    "https://api.adoptium.net/v3/binary/latest/8/ga/windows/x64/jre/hotspot/normal/eclipse"
fi

if [[ ! -f "$CACHE_DIR/nsis.zip" ]]; then
  echo "==> 下载 NSIS $NSIS_VERSION"
  curl -L --fail --retry 3 --max-time 300 \
    -o "$CACHE_DIR/nsis.zip" \
    "https://downloads.sourceforge.net/project/nsis/NSIS%203/$NSIS_VERSION/nsis-$NSIS_VERSION.zip"
fi

if [[ ! -x "$CACHE_DIR/nsis-$NSIS_VERSION/makensis.exe" ]]; then
  echo "==> 解压 NSIS"
  rm -rf "$CACHE_DIR/nsis-$NSIS_VERSION"
  unzip -q "$CACHE_DIR/nsis.zip" -d "$CACHE_DIR"
fi
NSIS_DIR="$CACHE_DIR/nsis-$NSIS_VERSION"

if [[ ! -f "$PKG_DIR/assets/pokerclock.ico" ]]; then
  echo "==> 生成应用图标"
  powershell -NoProfile -ExecutionPolicy Bypass \
    -File "$(cygpath -w "$PKG_DIR/assets/make-icon.ps1")" \
    -OutputPath "$(cygpath -w "$PKG_DIR/assets/pokerclock.ico")"
fi

echo "==> 组装应用目录"
APP_DIR="$BUILD_DIR/PokerClock"
rm -rf "$APP_DIR"
mkdir -p "$APP_DIR/app" "$APP_DIR/config"
cp "$APP_JAR" "$APP_DIR/app/pokerclock.jar"
cp "$PKG_DIR/config/pokerclock.env" "$APP_DIR/config/pokerclock.env"
cp "$PKG_DIR/package-readme.txt" "$APP_DIR/README.txt"

rm -rf "$BUILD_DIR/temurin"
mkdir -p "$BUILD_DIR/temurin"
unzip -q "$CACHE_DIR/temurin8-jre.zip" -d "$BUILD_DIR/temurin"
TEMURIN_HOME="$(find "$BUILD_DIR/temurin" -mindepth 1 -maxdepth 1 -type d | head -n 1)"
if [[ -z "$TEMURIN_HOME" ]]; then
  echo "Temurin JRE 压缩包结构异常。" >&2
  exit 1
fi
mkdir -p "$APP_DIR/runtime"
cp -a "$TEMURIN_HOME"/. "$APP_DIR/runtime/"
rm -rf "$BUILD_DIR/temurin"

if [[ ! -f "$APP_DIR/runtime/bin/javaw.exe" ]]; then
  echo "组装后的 runtime/bin/javaw.exe 不存在。" >&2
  exit 1
fi

echo "==> 编译原生启动器"
CSC="/c/Windows/Microsoft.NET/Framework64/v4.0.30319/csc.exe"
if [[ ! -f "$CSC" ]]; then
  CSC="/c/Windows/Microsoft.NET/Framework/v4.0.30319/csc.exe"
fi
if [[ ! -f "$CSC" ]]; then
  echo "找不到 .NET Framework 4 C# 编译器 (csc.exe)。" >&2
  exit 1
fi
(
  cd "$PKG_DIR"
  MSYS_NO_PATHCONV=1 "$CSC" \
    /nologo /target:winexe /platform:anycpu /optimize+ /codepage:65001 \
    /win32icon:'assets\pokerclock.ico' \
    /win32manifest:'launcher\app.manifest' \
    /out:'build\PokerClock\PokerClock.exe' \
    /reference:System.Windows.Forms.dll \
    /reference:System.Drawing.dll \
    'launcher\PokerClockLauncher.cs'
)

echo "==> 生成安装程序（默认安装目录：$INSTALL_DIR）"
# NSIS 的 Unicode 脚本需要 UTF-8 BOM；编辑工具可能丢失，构建前自动补上
NSI_FILE="$PKG_DIR/installer/pokerclock.nsi"
if [[ "$(head -c 3 "$NSI_FILE" | od -An -tx1 | tr -d ' \n')" != "efbbbf" ]]; then
  tmp_nsi="$NSI_FILE.tmp"
  printf '\xEF\xBB\xBF' > "$tmp_nsi"
  cat "$NSI_FILE" >> "$tmp_nsi"
  mv "$tmp_nsi" "$NSI_FILE"
fi
(
  cd "$PKG_DIR/installer"
  MSYS_NO_PATHCONV=1 "$NSIS_DIR/makensis.exe" /V2 "/DINSTALL_DIR=$INSTALL_DIR" pokerclock.nsi
)

echo "==> 生成便携版 zip"
rm -rf "$BUILD_DIR/portable"
mkdir -p "$BUILD_DIR/portable"
cp -a "$APP_DIR" "$BUILD_DIR/portable/PokerClock"
: > "$BUILD_DIR/portable/PokerClock/portable.flag"
rm -f "$DIST_DIR/PokerClock-Portable-$VERSION.zip"
if command -v zip >/dev/null 2>&1; then
  (
    cd "$BUILD_DIR/portable"
    zip -qr "$DIST_DIR/PokerClock-Portable-$VERSION.zip" PokerClock
  )
elif command -v jar >/dev/null 2>&1; then
  (
    cd "$BUILD_DIR/portable"
    jar cfM "$(cygpath -w "$DIST_DIR/PokerClock-Portable-$VERSION.zip")" PokerClock
  )
else
  powershell -NoProfile -Command \
    "Compress-Archive -Path '$(cygpath -w "$BUILD_DIR/portable/PokerClock")' -DestinationPath '$(cygpath -w "$DIST_DIR/PokerClock-Portable-$VERSION.zip")' -Force"
fi
rm -rf "$BUILD_DIR/portable"

(
  cd "$DIST_DIR"
  rm -f SHA256SUMS.txt
  sha256sum "PokerClock-Setup-$VERSION.exe" > SHA256SUMS.txt
  if [[ -f "PokerClock-Portable-$VERSION.zip" ]]; then
    sha256sum "PokerClock-Portable-$VERSION.zip" >> SHA256SUMS.txt
  fi
)

echo
echo "构建完成："
ls -lh "$DIST_DIR"
