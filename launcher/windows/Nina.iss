[Setup]
AppId={{8791818E-068E-4972-B6D9-EBAD8B18E114}
AppName=Nina
AppVersion={#NinaVersion}
AppPublisher=mari0w
AppPublisherURL=https://github.com/mari0w/nina-mc-mod
DefaultDirName={localappdata}\Programs\Nina
DisableProgramGroupPage=yes
PrivilegesRequired=lowest
ArchitecturesAllowed=x64compatible
ArchitecturesInstallIn64BitMode=x64compatible
OutputDir={#PackageDir}
OutputBaseFilename=NinaSetup
Compression=lzma2/fast
SolidCompression=yes
WizardStyle=modern
UninstallDisplayIcon={app}\Nina.exe

[Files]
Source: "{#AppImage}\*"; DestDir: "{app}"; Flags: ignoreversion recursesubdirs createallsubdirs

[Icons]
Name: "{userprograms}\Nina"; Filename: "{app}\Nina.exe"
Name: "{userdesktop}\Nina"; Filename: "{app}\Nina.exe"

[Run]
Filename: "{app}\Nina.exe"; Description: "{cm:LaunchProgram,Nina}"; Flags: nowait postinstall skipifsilent
