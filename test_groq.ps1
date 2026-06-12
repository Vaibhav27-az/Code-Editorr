$body = @{
    model = "llama3-8b-8192"
    messages = @(
        @{ role = "user"; content = "hello" }
    )
} | ConvertTo-Json -Depth 5

$headers = @{
    "Authorization" = "Bearer YOUR_GROQ_API_KEY_HERE"
    "Content-Type"  = "application/json"
}

try {
    $response = Invoke-RestMethod -Uri "https://api.groq.com/openai/v1/chat/completions" `
        -Method POST -Headers $headers -Body $body
    Write-Host "SUCCESS:"
    Write-Host $response.choices[0].message.content
} catch {
    Write-Host "ERROR STATUS: $($_.Exception.Response.StatusCode.value__)"
    $reader = New-Object System.IO.StreamReader($_.Exception.Response.GetResponseStream())
    Write-Host "ERROR BODY: $($reader.ReadToEnd())"
}
