@echo off
setlocal
net session >nul 2>&1
if errorlevel 1 (
    echo Yeu cau quyen Administrator. Dang mo lai bang UAC...
    powershell -NoProfile -Command "Start-Process -FilePath '%~f0' -Verb RunAs"
    exit /b
)

echo Dang mo Windows Firewall cho ZaloLite...
echo   TCP 9000 (chat/TLS), TCP 9001 (file), UDP 9009 (LAN discovery)
echo   Ap dung cho ca profile Private va Public (Windows Mobile Hotspot thuong la Public).

for %%P in (9000 9001) do (
    netsh advfirewall firewall delete rule name="ZaloLite TCP %%P" >nul 2>&1
    netsh advfirewall firewall add rule name="ZaloLite TCP %%P" dir=in action=allow protocol=TCP localport=%%P profile=private,public >nul
)
netsh advfirewall firewall delete rule name="ZaloLite UDP 9009" >nul 2>&1
netsh advfirewall firewall add rule name="ZaloLite UDP 9009" dir=in action=allow protocol=UDP localport=9009 profile=private,public >nul

echo.
echo Xong. Neu ban doi cong trong server.properties, hay sua localport trong script nay.
echo Bam phim bat ky de dong.
pause >nul
