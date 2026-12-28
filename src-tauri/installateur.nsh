; Pocket Launcher s'appelait Pocket Tools. Windows range les logiciels par nom : sans ce retrait,
; la mise à jour laisserait l'ancien à côté du nouveau.
!define ANCIEN "Pocket Tools"

!macro NSIS_HOOK_POSTINSTALL
  ; Cache d'affichage laissé par l'ancien identifiant ; le launcher n'y garde aucune donnée.
  RMDir /r "$LOCALAPPDATA\app.pocket.tools\EBWebView"
  RMDir "$LOCALAPPDATA\app.pocket.tools"
  ReadRegStr $R0 HKCU "Software\Microsoft\Windows\CurrentVersion\Uninstall\${ANCIEN}" "UninstallString"
  ${If} $R0 != ""
    ; Une mise à jour ne crée pas de raccourci : ceux de l'ancien nom sont repris ici.
    CreateShortcut "$SMPROGRAMS\${PRODUCTNAME}.lnk" "$INSTDIR\${MAINBINARYNAME}.exe"
    ${If} ${FileExists} "$DESKTOP\${ANCIEN}.lnk"
      CreateShortcut "$DESKTOP\${PRODUCTNAME}.lnk" "$INSTDIR\${MAINBINARYNAME}.exe"
    ${EndIf}
    ; Sans fenêtre, le désinstallateur garde les données.
    ExecWait '$R0 /S'
  ${EndIf}
!macroend
