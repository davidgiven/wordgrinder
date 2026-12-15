$ErrorActionPreference = 'Stop'

if ($args.Count -eq 0) {
    throw 'Supply the executable path followed by any arguments.'
}

# Use the Windows temp directory and isolate each invocation.
$executable = Get-Item -LiteralPath $args[0]
$tempDirectory = Join-Path ([IO.Path]::GetTempPath()) ([Guid]::NewGuid().ToString())
[void][IO.Directory]::CreateDirectory($tempDirectory)

try {
    $copy = Join-Path $tempDirectory $executable.Name
    Copy-Item -LiteralPath $executable.FullName -Destination $copy
    [Console]::Error.WriteLine("Launching $copy")

    # Escape arguments for the Windows executable, including empty strings and quotes.
    $arguments = for ($index = 1; $index -lt $args.Count; $index++) {
        $argument = [string]$args[$index] -replace '(\\*)"', '$1$1\"' -replace '(\\+)$', '$1$1'
        '"' + $argument + '"'
    }

    # Launch directly and preserve the executable's exit code.
    $startInfo = New-Object System.Diagnostics.ProcessStartInfo
    $startInfo.FileName = $copy
    $startInfo.Arguments = $arguments -join ' '
    $startInfo.UseShellExecute = $false
    $process = [Diagnostics.Process]::Start($startInfo)
    try {
        $process.WaitForExit()
        $status = $process.ExitCode
        if ($status -ne 0) {
            [Console]::Error.WriteLine("Executable exited with status $status (0x{0:X8})." -f $status)
        }
    }
    finally {
        $process.Dispose()
    }
}
finally {
    Remove-Item -LiteralPath $tempDirectory -Recurse -Force -ErrorAction Continue
}

exit $status
