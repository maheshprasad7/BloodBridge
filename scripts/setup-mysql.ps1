<#
.SYNOPSIS
    Locally initializes the BloodBridge MySQL 8.4 database and writes an untracked
    config/database.properties file without ever printing or committing credentials.
#>
param(
    [string]$MysqlExe = "C:\Program Files\MySQL\MySQL Server 8.4\bin\mysql.exe",
    [string]$DbHost = "localhost",
    [int]$Port = 3306,
    [string]$DatabaseName = "bloodbridge",
    [string]$DbUser = "root",
    [switch]$SkipSeed
)

$ErrorActionPreference = "Stop"

if (-not (Test-Path $MysqlExe)) {
    throw "mysql.exe not found at '$MysqlExe'."
}

$securePwd = Read-Host "Enter MySQL password for '$DbUser@$DbHost' (input hidden)" -AsSecureString
$bstr = [System.Runtime.InteropServices.Marshal]::SecureStringToBSTR($securePwd)
$plainPwd = $null

try {
    $plainPwd = [System.Runtime.InteropServices.Marshal]::PtrToStringAuto($bstr)
    $env:MYSQL_PWD = $plainPwd
    $OutputEncoding = [System.Text.UTF8Encoding]::new($false)

    Write-Host "1/4 Applying database/init_bloodbridge.sql and V5__donor_connection.sql to '$DatabaseName'..."
    Get-Content -Raw -Encoding UTF8 "database\init_bloodbridge.sql" | & $MysqlExe --default-character-set=utf8mb4 -h $DbHost -P $Port -u $DbUser
    if ($LASTEXITCODE -ne 0) {
        throw "Failed to execute database/init_bloodbridge.sql."
    }
    Get-Content -Raw -Encoding UTF8 "database\migrations\V5__donor_connection.sql" | & $MysqlExe --default-character-set=utf8mb4 -h $DbHost -P $Port -u $DbUser -D $DatabaseName
    if ($LASTEXITCODE -ne 0) {
        throw "Failed to execute database/migrations/V5__donor_connection.sql."
    }

    if (-not $SkipSeed) {
        $loadSeed = Read-Host "Load synthetic demo data from database/seed_demo.sql? [Y/n]"
        if ([string]::IsNullOrWhiteSpace($loadSeed) -or $loadSeed -match '^[Yy]') {
            Write-Host "2/4 Loading synthetic demonstration data..."
            Get-Content -Raw -Encoding UTF8 "database\seed_demo.sql" | & $MysqlExe --default-character-set=utf8mb4 -h $DbHost -P $Port -u $DbUser
            if ($LASTEXITCODE -ne 0) {
                throw "Failed to execute database/seed_demo.sql."
            }
            Get-Content -Raw -Encoding UTF8 "database\seed_donor_demo.sql" | & $MysqlExe --default-character-set=utf8mb4 -h $DbHost -P $Port -u $DbUser
            if ($LASTEXITCODE -ne 0) {
                throw "Failed to execute database/seed_donor_demo.sql."
            }
        }
    }

    Write-Host "3/4 Verifying tables, foreign keys, indexes, and row counts in '$DatabaseName'..."
    $verifySql = @"
SHOW TABLES;
SELECT TABLE_NAME, CONSTRAINT_NAME
FROM INFORMATION_SCHEMA.TABLE_CONSTRAINTS
WHERE CONSTRAINT_SCHEMA = '$DatabaseName' AND CONSTRAINT_TYPE = 'FOREIGN KEY'
ORDER BY TABLE_NAME, CONSTRAINT_NAME;
SELECT TABLE_NAME, COUNT(DISTINCT INDEX_NAME) AS index_count
FROM INFORMATION_SCHEMA.STATISTICS
WHERE TABLE_SCHEMA = '$DatabaseName'
GROUP BY TABLE_NAME
ORDER BY TABLE_NAME;
SELECT 'hospitals' AS tbl, COUNT(*) AS row_count FROM hospitals
UNION ALL SELECT 'app_users', COUNT(*) FROM app_users
UNION ALL SELECT 'compatibility_rules', COUNT(*) FROM compatibility_rules
UNION ALL SELECT 'blood_units', COUNT(*) FROM blood_units
UNION ALL SELECT 'blood_requests', COUNT(*) FROM blood_requests
UNION ALL SELECT 'request_allocations', COUNT(*) FROM request_allocations
UNION ALL SELECT 'donors', COUNT(*) FROM donors
UNION ALL SELECT 'donor_responses', COUNT(*) FROM donor_responses
UNION ALL SELECT 'donation_history', COUNT(*) FROM donation_history
UNION ALL SELECT 'audit_logs', COUNT(*) FROM audit_logs;
"@
    $verifySql | & $MysqlExe -h $DbHost -P $Port -u $DbUser -D $DatabaseName
    if ($LASTEXITCODE -ne 0) {
        throw "Database verification queries failed."
    }

    Write-Host "4/4 Writing untracked config/database.properties..."
    $jdbcUrl = "jdbc:mysql://${DbHost}:${Port}/${DatabaseName}?useSSL=false&allowPublicKeyRetrieval=true&connectionTimeZone=LOCAL"
    $propsContent = @"
# Local BloodBridge MySQL configuration (git-ignored — do not commit)
db.url=$jdbcUrl
db.username=$DbUser
db.password=$plainPwd
db.connectTimeoutSeconds=5
"@
    Set-Content -Path "config\database.properties" -Value $propsContent -Encoding UTF8
    Write-Host "Setup complete. Run 'mvn test' and 'mvn javafx:run' to verify."
} finally {
    $env:MYSQL_PWD = $null
    $plainPwd = $null
    if ($bstr -ne [IntPtr]::Zero) {
        [System.Runtime.InteropServices.Marshal]::ZeroFreeBSTR($bstr)
    }
}
