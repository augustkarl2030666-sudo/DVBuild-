#define AppName "DartVision NEO Ultimate"
[Setup]
AppId={{2586F2E0-2BDA-486B-A1FD-64CE2079A4D7}
AppName={#AppName}
AppVersion=0.1.6
AppPublisher=DartVision NEO Projekt
DefaultDirName=C:\Projekte\DartVision-NEO-Ultimate
DefaultGroupName={#AppName}
DisableProgramGroupPage=yes
OutputDir=..\Output
OutputBaseFilename=DartVision-NEO-Ultimate-Setup
Compression=lzma2/fast
SolidCompression=yes
WizardStyle=modern
PrivilegesRequired=lowest
ArchitecturesAllowed=x64compatible
ArchitecturesInstallIn64BitMode=x64compatible
UninstallDisplayIcon={app}\DartVision-NEO-Ultimate.exe
[Languages]
Name: "german"; MessagesFile: "compiler:Languages\German.isl"
[Tasks]
Name: "desktopicon"; Description: "Desktop-Verknuepfung erstellen"
[Files]
Source: "payload\*"; DestDir: "{app}"; Flags: ignoreversion recursesubdirs createallsubdirs
[Icons]
Name: "{group}\{#AppName}"; Filename: "{app}\DartVision-NEO-Ultimate.exe"
Name: "{autodesktop}\{#AppName}"; Filename: "{app}\DartVision-NEO-Ultimate.exe"; Tasks: desktopicon
[Run]
Filename: "{app}\DartVision-NEO-Ultimate.exe"; Description: "DartVision NEO Ultimate starten"; Flags: nowait postinstall skipifsilent
[Code]
function NextButtonClick(CurPageID: Integer): Boolean;
begin
  Result := True;
  if CurPageID = wpSelectDir then begin
    if DirExists(WizardDirValue) then begin
      if FileExists(AddBackslash(WizardDirValue) + 'DartVision-NEO-Ultimate.exe') then
        MsgBox('Dieses Ziel enthaelt bereits eine DartVision-Installation. Bitte einen neuen Ordner waehlen.', mbError, MB_OK)
      else
        MsgBox('Zielordner existiert bereits. Bitte einen neuen, noch nicht existierenden Ordner waehlen.', mbError, MB_OK);
      Result := False;
    end;
  end;
end;
function PrepareToInstall(var NeedsRestart: Boolean): String;
begin
  Result := '';
  if DirExists(ExpandConstant('{app}')) then
    Result := 'Ziel existiert bereits. Bestehende Ordner werden nicht ueberschrieben.';
end;
