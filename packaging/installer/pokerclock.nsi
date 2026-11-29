Unicode true

!include "MUI2.nsh"
!include "x64.nsh"

!define APP_NAME "PokerClock"
!define APP_NAME_CN "PokerClock 扑克赛事管理系统"
!define APP_VERSION "1.0.0"
!define APP_PUBLISHER "PokerClock"
!define APP_EXE "PokerClock.exe"
!define APP_REG_KEY "Software\PokerClock"

; 默认安装目录，可在构建时用 /DINSTALL_DIR=... 覆盖
!ifndef INSTALL_DIR
  !define INSTALL_DIR "D:\poker-clock"
!endif

Name "${APP_NAME_CN}"
BrandingText "${APP_NAME} ${APP_VERSION}"
OutFile "..\..\dist\PokerClock-Setup-${APP_VERSION}.exe"
InstallDir "${INSTALL_DIR}"
InstallDirRegKey HKCU "${APP_REG_KEY}" "InstallDir"
RequestExecutionLevel user
SetCompressor /SOLID lzma
SetCompressorDictSize 64

VIProductVersion "1.0.0.0"
VIAddVersionKey /LANG=2052 "ProductName" "${APP_NAME_CN}"
VIAddVersionKey /LANG=2052 "FileDescription" "${APP_NAME_CN} 安装程序"
VIAddVersionKey /LANG=2052 "FileVersion" "${APP_VERSION}"
VIAddVersionKey /LANG=2052 "ProductVersion" "${APP_VERSION}"
VIAddVersionKey /LANG=2052 "CompanyName" "${APP_PUBLISHER}"
VIAddVersionKey /LANG=2052 "LegalCopyright" "Copyright ${APP_PUBLISHER}"

!define MUI_ABORTWARNING
!define MUI_ICON "..\assets\pokerclock.ico"
!define MUI_UNICON "..\assets\pokerclock.ico"
!define MUI_WELCOMEPAGE_TITLE "欢迎安装 ${APP_NAME_CN}"
!define MUI_WELCOMEPAGE_TEXT "安装程序将把 PokerClock 安装到您的电脑。$\r$\n$\r$\nPokerClock 自带 Java 运行环境，目标电脑无需另外安装 Java。安装完成后可从桌面或开始菜单启动，浏览器会自动打开管理界面。$\r$\n$\r$\n程序默认安装到：${INSTALL_DIR}（可在下一步修改）。$\r$\n数据默认保存在：$LOCALAPPDATA\PokerClock\data，卸载时不会被删除。"

!insertmacro MUI_PAGE_WELCOME
!insertmacro MUI_PAGE_DIRECTORY
!insertmacro MUI_PAGE_COMPONENTS
!insertmacro MUI_PAGE_INSTFILES

!define MUI_FINISHPAGE_RUN "$INSTDIR\${APP_EXE}"
!define MUI_FINISHPAGE_RUN_TEXT "立即启动 PokerClock"
!define MUI_FINISHPAGE_SHOWREADME "$INSTDIR\README.txt"
!define MUI_FINISHPAGE_SHOWREADME_TEXT "查看使用说明"
!define MUI_FINISHPAGE_LINK "默认地址：http://localhost:8080   默认管理员口令：poker123"
!define MUI_FINISHPAGE_LINK_LOCATION "http://localhost:8080"
!insertmacro MUI_PAGE_FINISH

!insertmacro MUI_UNPAGE_CONFIRM
!insertmacro MUI_UNPAGE_INSTFILES

!insertmacro MUI_LANGUAGE "SimpChinese"

Function .onInit
    ${IfNot} ${RunningX64}
        MessageBox MB_ICONSTOP "PokerClock 需要 64 位 Windows 系统。" IDOK
        Abort
    ${EndIf}
FunctionEnd

Section "PokerClock 主程序（必需）" SecMain
    SectionIn RO
    ; 升级安装时先结束正在运行的旧版本，避免 jar 被占用
    nsExec::ExecToLog 'taskkill /IM ${APP_EXE} /T /F'
    Sleep 500

    SetOutPath "$INSTDIR"
    File /r "..\build\PokerClock\*.*"
    WriteUninstaller "$INSTDIR\Uninstall.exe"

    CreateDirectory "$SMPROGRAMS\PokerClock"
    CreateShortCut "$SMPROGRAMS\PokerClock\PokerClock.lnk" "$INSTDIR\${APP_EXE}" "" "$INSTDIR\${APP_EXE}" 0
    CreateShortCut "$SMPROGRAMS\PokerClock\打开数据目录.lnk" "$WINDIR\explorer.exe" '"$LOCALAPPDATA\PokerClock"'
    CreateShortCut "$SMPROGRAMS\PokerClock\卸载 PokerClock.lnk" "$INSTDIR\Uninstall.exe"

    WriteRegStr HKCU "${APP_REG_KEY}" "InstallDir" "$INSTDIR"
    WriteRegStr HKCU "Software\Microsoft\Windows\CurrentVersion\Uninstall\PokerClock" "DisplayName" "${APP_NAME_CN}"
    WriteRegStr HKCU "Software\Microsoft\Windows\CurrentVersion\Uninstall\PokerClock" "DisplayVersion" "${APP_VERSION}"
    WriteRegStr HKCU "Software\Microsoft\Windows\CurrentVersion\Uninstall\PokerClock" "Publisher" "${APP_PUBLISHER}"
    WriteRegStr HKCU "Software\Microsoft\Windows\CurrentVersion\Uninstall\PokerClock" "DisplayIcon" "$INSTDIR\${APP_EXE}"
    WriteRegStr HKCU "Software\Microsoft\Windows\CurrentVersion\Uninstall\PokerClock" "InstallLocation" "$INSTDIR"
    WriteRegStr HKCU "Software\Microsoft\Windows\CurrentVersion\Uninstall\PokerClock" "UninstallString" '"$INSTDIR\Uninstall.exe"'
    WriteRegStr HKCU "Software\Microsoft\Windows\CurrentVersion\Uninstall\PokerClock" "QuietUninstallString" '"$INSTDIR\Uninstall.exe" /S'
    WriteRegDWORD HKCU "Software\Microsoft\Windows\CurrentVersion\Uninstall\PokerClock" "NoModify" 1
    WriteRegDWORD HKCU "Software\Microsoft\Windows\CurrentVersion\Uninstall\PokerClock" "NoRepair" 1
SectionEnd

Section "创建桌面快捷方式" SecDesktop
    CreateShortCut "$DESKTOP\PokerClock.lnk" "$INSTDIR\${APP_EXE}" "" "$INSTDIR\${APP_EXE}" 0
SectionEnd

Section /o "开机自动启动（后台运行）" SecAutoStart
    WriteRegStr HKCU "Software\Microsoft\Windows\CurrentVersion\Run" "PokerClock" '"$INSTDIR\${APP_EXE}" --silent'
SectionEnd

LangString DESC_SecMain ${LANG_SIMPCHINESE} "PokerClock 主程序、内置 Java 运行环境及运行配置。"
LangString DESC_SecDesktop ${LANG_SIMPCHINESE} "在桌面创建 PokerClock 快捷方式。"
LangString DESC_SecAutoStart ${LANG_SIMPCHINESE} "登录 Windows 后自动在后台启动 PokerClock（不自动打开浏览器）。"

!insertmacro MUI_FUNCTION_DESCRIPTION_BEGIN
    !insertmacro MUI_DESCRIPTION_TEXT ${SecMain} $(DESC_SecMain)
    !insertmacro MUI_DESCRIPTION_TEXT ${SecDesktop} $(DESC_SecDesktop)
    !insertmacro MUI_DESCRIPTION_TEXT ${SecAutoStart} $(DESC_SecAutoStart)
!insertmacro MUI_FUNCTION_DESCRIPTION_END

Section "Uninstall"
    nsExec::ExecToLog 'taskkill /IM ${APP_EXE} /T /F'
    Sleep 500

    Delete "$DESKTOP\PokerClock.lnk"
    Delete "$SMPROGRAMS\PokerClock\PokerClock.lnk"
    Delete "$SMPROGRAMS\PokerClock\打开数据目录.lnk"
    Delete "$SMPROGRAMS\PokerClock\卸载 PokerClock.lnk"
    RMDir "$SMPROGRAMS\PokerClock"

    DeleteRegValue HKCU "Software\Microsoft\Windows\CurrentVersion\Run" "PokerClock"
    DeleteRegKey HKCU "Software\Microsoft\Windows\CurrentVersion\Uninstall\PokerClock"
    DeleteRegKey HKCU "${APP_REG_KEY}"

    Delete /REBOOTOK "$INSTDIR\${APP_EXE}"
    RMDir /r /REBOOTOK "$INSTDIR"

    ; 用户数据默认保留在 $LOCALAPPDATA\PokerClock，卸载不删除。
SectionEnd
