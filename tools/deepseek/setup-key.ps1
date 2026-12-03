$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Windows.Forms
Add-Type -AssemblyName System.Drawing
[System.Windows.Forms.Application]::EnableVisualStyles()

try {
    $probe = ConvertTo-SecureString -String 'local-encryption-check' -AsPlainText -Force
    $null = ConvertFrom-SecureString -SecureString $probe
    $probe.Dispose()
} catch {
    [void][System.Windows.Forms.MessageBox]::Show('当前隔离账户无法使用 Windows 用户加密。请使用桌面用户运行 setup-key.cmd。尚未读取任何密钥。', 'DeepSeek API 接入')
    exit 1
}

$form = New-Object System.Windows.Forms.Form
$form.Text = 'DeepSeek API 接入'
$form.ClientSize = New-Object System.Drawing.Size(540, 190)
$form.StartPosition = 'CenterScreen'
$form.FormBorderStyle = 'FixedDialog'
$form.MaximizeBox = $false
$form.MinimizeBox = $false
$form.TopMost = $true

$label = New-Object System.Windows.Forms.Label
$label.Text = "请粘贴 DeepSeek API Key：`r`n输入内容隐藏，使用 Windows 当前用户加密后保存在本机。"
$label.Location = New-Object System.Drawing.Point(20, 18)
$label.Size = New-Object System.Drawing.Size(500, 45)
$form.Controls.Add($label)

$inputBox = New-Object System.Windows.Forms.TextBox
$inputBox.Location = New-Object System.Drawing.Point(20, 72)
$inputBox.Size = New-Object System.Drawing.Size(500, 28)
$inputBox.UseSystemPasswordChar = $true
$form.Controls.Add($inputBox)

$save = New-Object System.Windows.Forms.Button
$save.Text = '加密保存'
$save.Location = New-Object System.Drawing.Point(315, 125)
$save.Size = New-Object System.Drawing.Size(100, 32)
$save.Add_Click({
    if (-not [string]::IsNullOrWhiteSpace($inputBox.Text)) {
        $form.DialogResult = [System.Windows.Forms.DialogResult]::OK
        $form.Close()
    }
})
$form.Controls.Add($save)
$form.AcceptButton = $save

$cancel = New-Object System.Windows.Forms.Button
$cancel.Text = '取消'
$cancel.Location = New-Object System.Drawing.Point(425, 125)
$cancel.Size = New-Object System.Drawing.Size(95, 32)
$cancel.DialogResult = [System.Windows.Forms.DialogResult]::Cancel
$form.Controls.Add($cancel)
$form.CancelButton = $cancel

try {
    if ($form.ShowDialog() -ne [System.Windows.Forms.DialogResult]::OK) {
        Write-Output 'Key setup cancelled.'
        exit 2
    }
    $secureKey = ConvertTo-SecureString -String $inputBox.Text.Trim() -AsPlainText -Force
    $inputBox.Clear()
    $keyDirectory = Join-Path $PSScriptRoot '.local'
    [void][System.IO.Directory]::CreateDirectory($keyDirectory)
    $encryptedKey = ConvertFrom-SecureString -SecureString $secureKey
    [System.IO.File]::WriteAllText((Join-Path $keyDirectory 'key.dpapi'), $encryptedKey, [System.Text.Encoding]::ASCII)
    $secureKey.Dispose()
    Write-Output 'Encrypted DeepSeek key saved. API verification is still required.'
} catch {
    [void][System.Windows.Forms.MessageBox]::Show('保存失败，请返回 Codex 检查。密钥没有输出到日志。', 'DeepSeek API 接入')
    Write-Error 'Could not save the encrypted key.'
    exit 1
} finally {
    $form.Dispose()
}
