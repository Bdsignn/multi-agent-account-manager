; Multi Muse x64, installation for current user. Run makensis in packaging/.
; Define APP_DIR (flat release folder), OUT_FILE and ICON_FILE on the command line.
Unicode True
ManifestDPIAware true
ManifestDPIAwareness PerMonitorV2
SetCompressor /SOLID lzma
SetCompressorDictSize 32
!include MUI2.nsh
!include x64.nsh
Name "Multi Muse"
OutFile "${OUT_FILE}"
InstallDir "$LOCALAPPDATA\Multi Muse"
RequestExecutionLevel user
ShowInstDetails show
ShowUninstDetails show
BrandingText "Multi Muse 0.9.5"
VIProductVersion 0.9.5.0
VIAddVersionKey "ProductName" "Multi Muse"
VIAddVersionKey "FileDescription" "Instal Multi Muse untuk Windows x64"
VIAddVersionKey "FileVersion" "0.9.5.0"
VIAddVersionKey "LegalCopyright" "Multi Muse contributors, upstream contributors"
!define EXE "multi-agent-account-manager.exe"
!define KEY "Software\Microsoft\Windows\CurrentVersion\Uninstall\Multi Muse"
!define MUI_ICON "${ICON_FILE}"
!define MUI_UNICON "${ICON_FILE}"
!define MUI_ABORTWARNING
!define MUI_WELCOMEPAGE_TITLE "Instal Multi Muse"
!define MUI_WELCOMEPAGE_TEXT "Versi 0.9.5 untuk Windows x64.$\r$\n$\r$\nTutup Multi Muse sebelum melanjutkan. Aplikasi memerlukan Microsoft Edge WebView2 Runtime.$\r$\n$\r$\nLokasi instalasi$\r$\n$INSTDIR"
!insertmacro MUI_PAGE_WELCOME
!insertmacro MUI_PAGE_INSTFILES
!define MUI_FINISHPAGE_RUN "$INSTDIR\${EXE}"
!define MUI_FINISHPAGE_RUN_TEXT "Buka Multi Muse"
!define MUI_FINISHPAGE_LINK "Unduh Microsoft Edge WebView2 Runtime"
!define MUI_FINISHPAGE_LINK_LOCATION "https://developer.microsoft.com/microsoft-edge/webview2/"
!insertmacro MUI_PAGE_FINISH
!insertmacro MUI_UNPAGE_CONFIRM
!insertmacro MUI_UNPAGE_INSTFILES
!insertmacro MUI_LANGUAGE "Indonesian"
Function .onInit
  ${IfNot} ${RunningX64}
    MessageBox MB_ICONSTOP "Versi ini memerlukan Windows x64."
    Abort
  ${EndIf}
FunctionEnd
Section "Multi Muse"
  SetShellVarContext current
  SetOutPath "$INSTDIR"
  File "/oname=${EXE}" "${APP_DIR}/Multi Muse.exe"
  File "${APP_DIR}/WebView2Loader.dll"
  File "${APP_DIR}/sing-box.exe"
  File "${APP_DIR}/BACA-DULU.txt"
  File "${APP_DIR}/LICENSE"
  File "${APP_DIR}/NOTICE"
  SetOutPath "$INSTDIR\third-party"
  File "${APP_DIR}/third-party/*.txt"
  SetOutPath "$INSTDIR"
  WriteUninstaller "$INSTDIR\uninstall.exe"
  CreateShortCut "$SMPROGRAMS\Multi Muse.lnk" "$INSTDIR\${EXE}"
  CreateShortCut "$DESKTOP\Multi Muse.lnk" "$INSTDIR\${EXE}"
  WriteRegStr HKCU "${KEY}" "DisplayName" "Multi Muse"
  WriteRegStr HKCU "${KEY}" "DisplayVersion" "0.9.5"
  WriteRegStr HKCU "${KEY}" "DisplayIcon" "$INSTDIR\${EXE}"
  WriteRegStr HKCU "${KEY}" "Publisher" "Multi Muse"
  WriteRegStr HKCU "${KEY}" "InstallLocation" "$INSTDIR"
  WriteRegStr HKCU "${KEY}" "UninstallString" '$\"$INSTDIR\uninstall.exe$\"'
  WriteRegDWORD HKCU "${KEY}" "NoModify" 1
  WriteRegDWORD HKCU "${KEY}" "NoRepair" 1
SectionEnd
Section "Uninstall"
  SetShellVarContext current
  Delete "$SMPROGRAMS\Multi Muse.lnk"
  Delete "$DESKTOP\Multi Muse.lnk"
  Delete "$INSTDIR\${EXE}"
  Delete "$INSTDIR\sing-box.exe"
  Delete "$INSTDIR\WebView2Loader.dll"
  Delete "$INSTDIR\BACA-DULU.txt"
  Delete "$INSTDIR\LICENSE"
  Delete "$INSTDIR\NOTICE"
  Delete "$INSTDIR\third-party\WebView2-LICENSE.txt"
  Delete "$INSTDIR\third-party\WebView2-NOTICE.txt"
  Delete "$INSTDIR\third-party\LLVM.txt"
  Delete "$INSTDIR\third-party\lobehub.txt"
  Delete "$INSTDIR\third-party\world-atlas.txt"
  Delete "$INSTDIR\third-party\world-countries.txt"
  Delete "$INSTDIR\third-party\sing-box.txt"
  Delete "$INSTDIR\third-party\GPL-3.0.txt"
  RMDir "$INSTDIR\third-party"
  Delete "$INSTDIR\uninstall.exe"
  RMDir "$INSTDIR"
  DeleteRegKey HKCU "${KEY}"
SectionEnd
