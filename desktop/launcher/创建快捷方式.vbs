Set shell = CreateObject("WScript.Shell")
Set fso = CreateObject("Scripting.FileSystemObject")

base = fso.GetParentFolderName(WScript.ScriptFullName)
target = base & "\AVBox.bat"
icon = base & "\AVBox.ico"

If Not fso.FileExists(target) Then
    MsgBox "AVBox.bat not found next to this script:" & vbCrLf & target, vbExclamation, "AVBox"
    WScript.Quit 1
End If

If Not fso.FileExists(icon) Then
    MsgBox "AVBox.ico not found next to this script:" & vbCrLf & icon, vbExclamation, "AVBox"
    WScript.Quit 1
End If

CreateLink shell.SpecialFolders("Desktop") & "\AVBox.lnk"
CreateLink shell.SpecialFolders("Programs") & "\AVBox.lnk"

MsgBox "Shortcuts created on the Desktop and in the Start Menu." & vbCrLf & vbCrLf & "You can delete this script afterwards.", vbInformation, "AVBox"

Sub CreateLink(linkPath)
    Set shortcut = shell.CreateShortcut(linkPath)
    shortcut.TargetPath = target
    shortcut.WorkingDirectory = base
    shortcut.IconLocation = icon & ",0"
    shortcut.Description = "AVBox Desktop"
    shortcut.Save
End Sub
