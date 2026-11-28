; Instalador de D011 para Windows (Inno Setup 6).
; Antes hay que empaquetar con PyInstaller (dist\D011). Compilar: ISCC.exe d011.iss
; Instala en C:\Program Files\D011, con las imágenes en C:\Program Files\D011\imagenes.

; La versión viene de VERSION en reproductor.py (paso4.ps1 la pasa con /DVersion=…)
#ifndef Version
  #define Version "0.0.0"
#endif

[Setup]
AppId={{C9F086BD-39D0-4B39-A004-BBE1520FBCCD}
AppName=D011 Reproductor
AppVersion={#Version}
AppVerName=D011 Reproductor {#Version}
AppPublisher=D011
DefaultDirName={autopf}\D011
DefaultGroupName=D011
DisableProgramGroupPage=yes
PrivilegesRequired=admin
ArchitecturesAllowed=x64compatible
ArchitecturesInstallIn64BitMode=x64compatible
OutputDir=salida
OutputBaseFilename=D011-Setup-{#Version}
SetupIconFile=d011.ico
UninstallDisplayIcon={app}\D011.exe
UninstallDisplayName=D011 Reproductor
Compression=lzma2/max
SolidCompression=yes
WizardStyle=modern

[Languages]
Name: "spanish"; MessagesFile: "compiler:Languages\Spanish.isl"

[Tasks]
Name: "escritorio"; Description: "{cm:CreateDesktopIcon}"; GroupDescription: "{cm:AdditionalIcons}"; Flags: unchecked

[Files]
Source: "dist\D011\*"; DestDir: "{app}"; Flags: ignoreversion recursesubdirs createallsubdirs
; Si el usuario ya puso sus propias imágenes, una actualización no se las pisa
Source: "imagenes\*"; DestDir: "{app}\imagenes"; Flags: onlyifdoesntexist

[Icons]
Name: "{autoprograms}\D011"; Filename: "{app}\D011.exe"
Name: "{autodesktop}\D011"; Filename: "{app}\D011.exe"; Tasks: escritorio

[Run]
Filename: "{app}\D011.exe"; Description: "{cm:LaunchProgram,D011}"; Flags: nowait postinstall skipifsilent
