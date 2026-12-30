; ============================================================================
; Krono Browser — Windows NSIS Installer Hooks
; Registers Krono Browser in "Applications par défaut" (StartMenuInternet,
; Capabilities, URLAssociations http/https, FileAssociations .pdf/.html/.htm)
; ============================================================================

!macro NSIS_HOOK_POSTINSTALL
  WriteRegStr HKCU "Software\Clients\StartMenuInternet\Krono Browser" "" "Krono Browser"
  WriteRegStr HKCU "Software\Clients\StartMenuInternet\Krono Browser\Capabilities" "ApplicationName" "Krono Browser"
  WriteRegStr HKCU "Software\Clients\StartMenuInternet\Krono Browser\Capabilities" "ApplicationDescription" "Navigateur modulaire pour tâches longues, téléchargements IDM 8 segments et lecture PDF."
  WriteRegStr HKCU "Software\Clients\StartMenuInternet\Krono Browser\Capabilities" "ApplicationIcon" "$INSTDIR\${MAINBINARYNAME}.exe,0"

  WriteRegStr HKCU "Software\Clients\StartMenuInternet\Krono Browser\DefaultIcon" "" "$INSTDIR\${MAINBINARYNAME}.exe,0"
  WriteRegStr HKCU "Software\Clients\StartMenuInternet\Krono Browser\shell\open\command" "" '"$INSTDIR\${MAINBINARYNAME}.exe" "%1"'

  WriteRegStr HKCU "Software\Clients\StartMenuInternet\Krono Browser\Capabilities\URLAssociations" "http" "KronoBrowserURL"
  WriteRegStr HKCU "Software\Clients\StartMenuInternet\Krono Browser\Capabilities\URLAssociations" "https" "KronoBrowserURL"

  WriteRegStr HKCU "Software\Clients\StartMenuInternet\Krono Browser\Capabilities\FileAssociations" ".html" "KronoBrowserHTML"
  WriteRegStr HKCU "Software\Clients\StartMenuInternet\Krono Browser\Capabilities\FileAssociations" ".htm" "KronoBrowserHTML"
  WriteRegStr HKCU "Software\Clients\StartMenuInternet\Krono Browser\Capabilities\FileAssociations" ".xhtml" "KronoBrowserHTML"
  WriteRegStr HKCU "Software\Clients\StartMenuInternet\Krono Browser\Capabilities\FileAssociations" ".pdf" "KronoBrowserPDF"
  WriteRegStr HKCU "Software\Clients\StartMenuInternet\Krono Browser\Capabilities\FileAssociations" ".svg" "KronoBrowserHTML"
  WriteRegStr HKCU "Software\Clients\StartMenuInternet\Krono Browser\Capabilities\FileAssociations" ".webp" "KronoBrowserHTML"

  WriteRegStr HKCU "Software\Classes\KronoBrowserURL" "" "Krono Browser Web Link"
  WriteRegStr HKCU "Software\Classes\KronoBrowserURL\DefaultIcon" "" "$INSTDIR\${MAINBINARYNAME}.exe,0"
  WriteRegStr HKCU "Software\Classes\KronoBrowserURL\shell\open\command" "" '"$INSTDIR\${MAINBINARYNAME}.exe" "%1"'

  WriteRegStr HKCU "Software\Classes\KronoBrowserHTML" "" "Krono Browser Document HTML"
  WriteRegStr HKCU "Software\Classes\KronoBrowserHTML\DefaultIcon" "" "$INSTDIR\${MAINBINARYNAME}.exe,0"
  WriteRegStr HKCU "Software\Classes\KronoBrowserHTML\shell\open\command" "" '"$INSTDIR\${MAINBINARYNAME}.exe" "%1"'

  WriteRegStr HKCU "Software\Classes\KronoBrowserPDF" "" "Krono Browser Document PDF"
  WriteRegStr HKCU "Software\Classes\KronoBrowserPDF\DefaultIcon" "" "$INSTDIR\${MAINBINARYNAME}.exe,0"
  WriteRegStr HKCU "Software\Classes\KronoBrowserPDF\shell\open\command" "" '"$INSTDIR\${MAINBINARYNAME}.exe" "%1"'

  WriteRegStr HKCU "Software\RegisteredApplications" "Krono Browser" "Software\Clients\StartMenuInternet\Krono Browser\Capabilities"
!macroend

!macro NSIS_HOOK_POSTUNINSTALL
  DeleteRegKey HKCU "Software\Clients\StartMenuInternet\Krono Browser"
  DeleteRegKey HKCU "Software\Classes\KronoBrowserURL"
  DeleteRegKey HKCU "Software\Classes\KronoBrowserHTML"
  DeleteRegKey HKCU "Software\Classes\KronoBrowserPDF"
  DeleteRegValue HKCU "Software\RegisteredApplications" "Krono Browser"
!macroend
