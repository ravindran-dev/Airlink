Add-Type -AssemblyName System.Drawing

$sourcePath = 'c:\Airlink\app\src\logo.png'
$img = [System.Drawing.Image]::FromFile($sourcePath)

# 192x192 for legacy icons
$bmp192 = New-Object System.Drawing.Bitmap(192, 192)
$graph192 = [System.Drawing.Graphics]::FromImage($bmp192)
$graph192.InterpolationMode = [System.Drawing.Drawing2D.InterpolationMode]::HighQualityBicubic
$graph192.DrawImage($img, 0, 0, 192, 192)
$bmp192.Save('c:\Airlink\app\src\main\res\mipmap-xxxhdpi\ic_launcher_airlink.png', [System.Drawing.Imaging.ImageFormat]::Png)
$bmp192.Save('c:\Airlink\app\src\main\res\mipmap-xxxhdpi\ic_launcher_airlink_round.png', [System.Drawing.Imaging.ImageFormat]::Png)

# 108x108 for adaptive foreground
$bmp108 = New-Object System.Drawing.Bitmap(108, 108)
$graph108 = [System.Drawing.Graphics]::FromImage($bmp108)
$graph108.InterpolationMode = [System.Drawing.Drawing2D.InterpolationMode]::HighQualityBicubic
$graph108.DrawImage($img, 0, 0, 108, 108)
$bmp108.Save('c:\Airlink\app\src\main\res\mipmap-xxxhdpi\ic_launcher_airlink_foreground.png', [System.Drawing.Imaging.ImageFormat]::Png)

$graph192.Dispose()
$bmp192.Dispose()
$graph108.Dispose()
$bmp108.Dispose()
$img.Dispose()
