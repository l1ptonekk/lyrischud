# Lyrics HUD: reads what Spotify is playing from the Windows media controls.
# Prints one JSON line twice a second. Reads only, changes nothing.
param([int]$ParentPid)
$ErrorActionPreference = 'Stop'
[Console]::OutputEncoding = New-Object System.Text.UTF8Encoding $false

function Send($obj) {
    [Console]::Out.WriteLine((ConvertTo-Json -InputObject $obj -Compress))
    [Console]::Out.Flush()
}

try {
    Add-Type -AssemblyName System.Runtime.WindowsRuntime
    $asTask = ([System.WindowsRuntimeSystemExtensions].GetMethods() | Where-Object {
        $_.Name -eq 'AsTask' -and $_.GetParameters().Count -eq 1 -and
        $_.GetParameters()[0].ParameterType.Name -eq 'IAsyncOperation`1' })[0]

    function Await($operation, $type) {
        $task = $asTask.MakeGenericMethod($type).Invoke($null, @($operation))
        if (-not $task.Wait(3000)) { throw 'Windows did not answer in time' }
        $task.Result
    }

    $null = [Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager, Windows.Media.Control, ContentType = WindowsRuntime]
    $null = [Windows.Storage.Streams.IRandomAccessStreamWithContentType, Windows.Storage.Streams, ContentType = WindowsRuntime]
    $managerType = [Windows.Media.Control.GlobalSystemMediaTransportControlsSessionManager]
    $propsType = [Windows.Media.Control.GlobalSystemMediaTransportControlsSessionMediaProperties]
    $manager = Await ($managerType::RequestAsync()) $managerType
} catch {
    Send @{ error = "$($_.Exception.Message)" }
    exit 1
}

$lastTrack = ''
$lastCover = ''
$coverTries = 0

while (Get-Process -Id $ParentPid -ErrorAction SilentlyContinue) {
    try {
        $session = $manager.GetSessions() | Where-Object { $_.SourceAppUserModelId -like '*Spotify*' } | Select-Object -First 1
        if ($null -eq $session) {
            Send @{ none = $true }
        } else {
            $props = Await ($session.TryGetMediaPropertiesAsync()) $propsType
            $timeline = $session.GetTimelineProperties()
            $playing = "$($session.GetPlaybackInfo().PlaybackStatus)" -eq 'Playing'
            $position = $timeline.Position.TotalMilliseconds
            $duration = $timeline.EndTime.TotalMilliseconds
            if ($playing -and $timeline.LastUpdatedTime.Year -gt 2000) {
                $position += ([DateTimeOffset]::UtcNow - $timeline.LastUpdatedTime).TotalMilliseconds
            }
            $data = @{
                title = "$($props.Title)"; artist = "$($props.Artist)"; album = "$($props.AlbumTitle)"
                playing = $playing; position = [long]$position; duration = [long]$duration
            }

            $track = "$($props.Title)|$($props.Artist)"
            if ($track -ne $lastTrack) { $lastTrack = $track; $coverTries = 8 }
            # the cover often arrives a moment after the title
            if ($coverTries -gt 0 -and $null -ne $props.Thumbnail) {
                $coverTries--
                try {
                    $stream = Await ($props.Thumbnail.OpenReadAsync()) ([Windows.Storage.Streams.IRandomAccessStreamWithContentType])
                    $reader = [System.IO.WindowsRuntimeStreamExtensions]::AsStreamForRead($stream)
                    $memory = New-Object System.IO.MemoryStream
                    $reader.CopyTo($memory)
                    $cover = [Convert]::ToBase64String($memory.ToArray())
                    $reader.Dispose()
                    if ($cover -ne $lastCover) { $lastCover = $cover; $data.cover = $cover }
                } catch { }
            }
            Send $data
        }
    } catch {
        Send @{ error = "$($_.Exception.Message)" }
        Start-Sleep -Seconds 3
    }
    Start-Sleep -Milliseconds 500
}
