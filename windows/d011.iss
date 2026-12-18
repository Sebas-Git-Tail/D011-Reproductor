; Instalador de D011 para Windows (Inno Setup 6). Lo arma Compilar-en-Windows.bat, que antes compila y
; junta todo en una carpeta (windeployqt). Instala en C:\Program Files\D011, con la interfaz en
; C:\Program Files\D011\interfaz y las imágenes en C:\Program Files\D011\imagenes.

; La versión viene del project(D011 VERSION …) de CMakeLists.txt (el .bat la pasa con /DVersion=…)
#ifndef Version
  #define Version "0.0.0"
#endif
#ifndef Carpeta
  #define Carpeta "salida\D011"
#endif
#ifndef Salida
  #define Salida "salida"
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
OutputDir={#Salida}
OutputBaseFilename=D011-Setup-{#Version}
SetupIconFile=..\d011.ico
UninstallDisplayIcon={app}\D011.exe
UninstallDisplayName=D011 Reproductor
Compression=lzma2/max
SolidCompression=yes
WizardStyle=modern

[Languages]
Name: "spanish"; MessagesFile: "compiler:Languages\Spanish.isl"

[Tasks]
Name: "escritorio"; Description: "{cm:CreateDesktopIcon}"; GroupDescription: "{cm:AdditionalIcons}"; Flags: unchecked

[InstallDelete]
; Lo que dejaba la versión en Python (1.x, con PyInstaller): la 2.0 es un solo programa en C++
Type: filesandordirs; Name: "{app}\_internal"
Type: files; Name: "{app}\D011-consola.exe"

[Files]
Source: "{#Carpeta}\*"; DestDir: "{app}"; Excludes: "imagenes\*"; Flags: ignoreversion recursesubdirs createallsubdirs
; Si el usuario ya puso sus propias imágenes, una actualización no se las pisa
Source: "{#Carpeta}\imagenes\*"; DestDir: "{app}\imagenes"; Flags: onlyifdoesntexist

[Icons]
Name: "{autoprograms}\D011"; Filename: "{app}\D011.exe"
Name: "{autodesktop}\D011"; Filename: "{app}\D011.exe"; Tasks: escritorio

[Run]
Filename: "{app}\D011.exe"; Description: "{cm:LaunchProgram,D011}"; Flags: nowait postinstall skipifsilent
