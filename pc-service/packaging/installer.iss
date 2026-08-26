#define MyAppName "Control Remoto Multimedia"
#define MyAppVersion "1.0.0"
#define MyAppPublisher "Control Remoto Multimedia"
#define MyAppExeName "ControlRemotoMultimedia.exe"

[Setup]
AppId={{7E1C9C3A-4B7B-4F2E-9C5B-2C7C6F6F1A11}
AppName={#MyAppName}
AppVersion={#MyAppVersion}
AppPublisher={#MyAppPublisher}
DefaultDirName={localappdata}\Programs\{#MyAppName}
DefaultGroupName={#MyAppName}
DisableProgramGroupPage=yes
LicenseFile=license_installer.txt
OutputDir=installer_output
OutputBaseFilename=ControlRemotoMultimedia-Setup
Compression=lzma
SolidCompression=yes
WizardStyle=modern
SetupIconFile=app_icon.ico
UninstallDisplayIcon={app}\{#MyAppExeName}
ArchitecturesInstallIn64BitMode=x64compatible
PrivilegesRequired=lowest
; Same mutex name the app itself holds while running (single_instance.py).
; Without this, Setup/uninstall try to write/delete the .exe while it's
; still running and locked, and Windows blocks it -- which is what showed
; up as "still installed" during uninstall. With AppMutex, Setup detects
; this up front and asks the user to close it first; CloseApplications
; additionally lets it detect and offer to close it automatically via
; Windows Restart Manager, even against an older build that predates the
; mutex.
AppMutex=Global\ControlRemotoMultimedia_SingleInstance_7E1C9C3A4B7B4F2E
CloseApplications=yes
RestartApplications=no

[Languages]
Name: "spanish"; MessagesFile: "compiler:Languages\Spanish.isl"
Name: "english"; MessagesFile: "compiler:Default.isl"

[Tasks]
Name: "startupicon"; Description: "Iniciar automaticamente al iniciar sesion en Windows"; GroupDescription: "Opciones adicionales:"; Flags: checkedonce
Name: "desktopicon"; Description: "Crear un acceso directo en el escritorio"; GroupDescription: "Opciones adicionales:"; Flags: unchecked

[Files]
Source: "dist\ControlRemotoMultimedia.exe"; DestDir: "{app}"; Flags: ignoreversion

[Icons]
Name: "{group}\{#MyAppName}"; Filename: "{app}\{#MyAppExeName}"
Name: "{group}\Desinstalar {#MyAppName}"; Filename: "{uninstallexe}"
Name: "{autodesktop}\{#MyAppName}"; Filename: "{app}\{#MyAppExeName}"; Tasks: desktopicon

[Registry]
Root: HKCU; Subkey: "Software\Microsoft\Windows\CurrentVersion\Run"; ValueType: string; ValueName: "ControlRemotoMultimedia"; ValueData: """{app}\{#MyAppExeName}"""; Flags: uninsdeletevalue; Tasks: startupicon

[Run]
Filename: "{app}\{#MyAppExeName}"; Description: "Ejecutar {#MyAppName} ahora"; Flags: nowait postinstall skipifsilent

[UninstallRun]
Filename: "{cmd}"; Parameters: "/C taskkill /IM {#MyAppExeName} /F"; Flags: runhidden; RunOnceId: "KillApp"
