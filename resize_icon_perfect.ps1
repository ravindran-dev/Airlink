Add-Type -AssemblyName System.Drawing

$sourcePath = 'c:\Airlink\app\src\icon.png'
$img = [System.Drawing.Image]::FromFile($sourcePath)

# 192x192 for legacy icons (xxxhdpi)
$bmp192 = New-Object System.Drawing.Bitmap(192, 192)
$graph192 = [System.Drawing.Graphics]::FromImage($bmp192)
$graph192.InterpolationMode = [System.Drawing.Drawing2D.InterpolationMode]::HighQualityBicubic
$graph192.DrawImage($img, 0, 0, 192, 192)
$bmp192.Save('c:\Airlink\app\src\main\res\mipmap-xxxhdpi\ic_launcher_airlink.png', [System.Drawing.Imaging.ImageFormat]::Png)
$bmp192.Save('c:\Airlink\app\src\main\res\mipmap-xxxhdpi\ic_launcher_airlink_round.png', [System.Drawing.Imaging.ImageFormat]::Png)

# 432x432 for adaptive foreground (xxxhdpi, 108dp * 4)
$bmp432 = New-Object System.Drawing.Bitmap(432, 432)
$graph432 = [System.Drawing.Graphics]::FromImage($bmp432)
$graph432.InterpolationMode = [System.Drawing.Drawing2D.InterpolationMode]::HighQualityBicubic
$graph432.DrawImage($img, 0, 0, 432, 432)
$bmp432.Save('c:\Airlink\app\src\main\res\mipmap-xxxhdpi\ic_launcher_airlink_foreground.png', [System.Drawing.Imaging.ImageFormat]::Png)

$graph192.Dispose()
$bmp192.Dispose()
$graph432.Dispose()
$bmp432.Dispose()
$img.Dispose()
