@echo off
chcp 65001 >nul
cd /d %~dp0
where python >nul 2>nul || (echo 没装 Python，去 python.org 装，勾 Add to PATH & pause & exit /b)
python -m pip install --quiet mss pillow
echo 依赖装好了，正在启动被控端...
python pc_agent.py --port 8770
pause
