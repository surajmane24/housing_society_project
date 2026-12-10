@echo off
REM Copies the agents, skills and slash commands from claude-setup\ into .claude\
REM so Claude Code can find them. Run once from D:\PROJECTS\HSP (double-click is fine).
cd /d "%~dp0"
xcopy "claude-setup" ".claude" /E /I /Y
echo.
echo Done. Agents, skills and commands are now in .claude\
echo Start Claude Code here with:  claude   then type  /agents  to check.
pause
